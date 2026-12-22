package p6_client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.websocket.api.Callback;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.client.ClientUpgradeRequest;
import org.eclipse.jetty.websocket.client.WebSocketClient;

// Samme HTTP/1.1-klient bevarer sessionscookien fra /csrf til WebSocket-handshaket.
public final class ChatClient implements AutoCloseable, Session.Listener.AutoDemanding {
    private final ObjectMapper json = new ObjectMapper();
    private final WebSocketClient client;
    private final Consumer<JsonNode> messages;
    private final Consumer<String> errors;
    private final Map<String, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
    private Session session;
    private volatile boolean closing;

    public ChatClient(Consumer<JsonNode> messages, Consumer<String> errors) {
        this.messages = messages;
        this.errors = errors;
        HttpClient http = new HttpClient();
        // Stol på projektets lokale certifikat, og behold kontrollen af værtsnavnet.
        SslContextFactory.Client tls = new SslContextFactory.Client();
        tls.setTrustStorePath(Path.of(System.getenv().getOrDefault(
                "SSL_KEY_STORE", "certs/localhost.p12").replaceFirst("^file:", "")).toAbsolutePath().toString());
        tls.setTrustStorePassword(System.getenv().getOrDefault("SSL_KEY_STORE_PASSWORD", "local_dev_password"));
        tls.setTrustStoreType("PKCS12");
        http.setSslContextFactory(tls);
        client = new WebSocketClient(http);
    }

    public void connect(URI server) throws Exception {
        if (!"https".equals(server.getScheme()) || server.getHost() == null) {
            throw new IllegalArgumentException("Serveradressen skal være https://værtsnavn[:port]");
        }
        client.start();
        // 1. Hent CSRF-tokenet. HTTP-klienten gemmer automatisk sessionscookien fra svaret.
        var response = client.getHttpClient().newRequest(server.resolve("/csrf"))
                .timeout(10, TimeUnit.SECONDS).send();
        if (response.getStatus() != 200) {
            throw new IllegalStateException("Kunne ikke hente CSRF-token: HTTP " + response.getStatus());
        }
        // 2. Læs tokenet fra serverens JSON-svar: { "token": "..." }.
        String token = json.readTree(response.getContentAsString()).required("token").asText();
        ClientUpgradeRequest upgrade = new ClientUpgradeRequest();
        upgrade.setHeader("Origin", "https://" + server.getRawAuthority());
        // 3. Send tokenet som header ved åbningen. Samme HTTP-klient sender sessionscookien med.
        // Serverens egentlige tokenkontrol sker i authenticate-beskeden nedenfor.
        upgrade.setHeader("X-CSRF-TOKEN", token);
        URI socket = URI.create("wss://" + server.getRawAuthority() + "/ws/chat");
        session = client.connect(this, socket, upgrade).get(10, TimeUnit.SECONDS);
        // 4. Send tokenet som første WebSocket-besked, og vent på serverens bekræftelse.
        // ChatHandler sammenligner det med tokenet fra sessionen. Et forkert token afvises.
        request("authenticate", Map.of("token", token));
    }

    public JsonNode createRoom(String name) throws Exception {
        return request("createRoom", Map.of("room_name", name));
    }

    public void joinRoom(String id) throws Exception {
        request("joinRoom", Map.of("room_id", id));
    }

    public void chat(String room, String sender, String content) throws Exception {
        request("chat", Map.of("room_id", room, "sender", sender, "content", content));
    }

    private JsonNode request(String type, Map<String, String> payload) throws Exception {
        String id = UUID.randomUUID().toString();
        CompletableFuture<JsonNode> result = new CompletableFuture<>();
        pending.put(id, result);
        try {
            session.sendText(json.writeValueAsString(Map.of(
                    "type", type, "requestId", id, "payload", payload)),
                    Callback.from(() -> {}, result::completeExceptionally));
            return result.get(10, TimeUnit.SECONDS);
        } finally {
            pending.remove(id);
        }
    }

    @Override
    public void onWebSocketText(String text) {
        try {
            JsonNode response = json.readTree(text);
            JsonNode payload = response.path("payload");
            CompletableFuture<JsonNode> result = pending.get(response.path("requestId").asText());
            if ("error".equals(response.path("type").asText())) {
                String error = payload.path("code").asText() + ": " + payload.path("message").asText();
                if (result != null) result.completeExceptionally(new IllegalStateException(error));
                else errors.accept(error);
            } else {
                if ("chatMessage".equals(response.path("type").asText())) messages.accept(payload);
                if (result != null) result.complete(payload);
            }
        } catch (Exception exception) {
            onWebSocketError(exception);
        }
    }

    @Override
    public void onWebSocketError(Throwable error) {
        pending.values().forEach(future -> future.completeExceptionally(error));
        if (!closing) errors.accept("Chatforbindelsen fejlede: " + error.getMessage());
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        pending.values().forEach(future -> future.completeExceptionally(
                new IllegalStateException("Forbindelsen blev lukket: " + status + " " + reason)));
        if (!closing) errors.accept("Forbindelsen er lukket (" + status + ").");
    }

    public boolean isOpen() {
        return session != null && session.isOpen();
    }

    @Override
    public void close() throws Exception {
        closing = true;
        if (session != null) session.close();
        client.stop();
    }
}

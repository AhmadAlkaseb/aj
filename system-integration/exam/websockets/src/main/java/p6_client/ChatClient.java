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

public final class ChatClient implements AutoCloseable, Session.Listener.AutoDemanding {
    private static final int TIMEOUT_SECONDS = 10;

    private final ObjectMapper json = new ObjectMapper();
    private final WebSocketClient client;
    private final Consumer<JsonNode> onMessage;
    private final Consumer<String> onError;
    private final Map<String, CompletableFuture<JsonNode>> pendingRequests = new ConcurrentHashMap<>();
    private Session session;
    private volatile boolean closing;

    public ChatClient(Consumer<JsonNode> onMessage, Consumer<String> onError) {
        this.onMessage = onMessage;
        this.onError = onError;
        client = createWebSocketClient();
    }

    // Forbindelse og chatoperationer

    public void connect(URI server) throws Exception {
        if (!"https".equals(server.getScheme()) || server.getHost() == null) {
            throw new IllegalArgumentException("Serveradressen skal være https://værtsnavn[:port]");
        }

        client.start();
        String token = fetchCsrfToken(server);
        openWebSocket(server, token);

        // Vent på, at serveren godkender tokenet, før chatten kan bruges.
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

    public boolean isOpen() {
        return session != null && session.isOpen();
    }

    // Hjælpemetoder til TLS og åbning af forbindelsen

    private WebSocketClient createWebSocketClient() {
        String certificatePath = System.getenv().getOrDefault("SSL_KEY_STORE", "certs/localhost.p12");
        String certificatePassword = System.getenv().getOrDefault("SSL_KEY_STORE_PASSWORD", "local_dev_password");
        Path trustStore = Path.of(certificatePath.replaceFirst("^file:", "")).toAbsolutePath();

        // Stol på projektets lokale certifikat, og behold kontrollen af værtsnavnet.
        SslContextFactory.Client tls = new SslContextFactory.Client();
        tls.setTrustStorePath(trustStore.toString());
        tls.setTrustStorePassword(certificatePassword);
        tls.setTrustStoreType("PKCS12");

        HttpClient http = new HttpClient();
        http.setSslContextFactory(tls);
        return new WebSocketClient(http);
    }

    private String fetchCsrfToken(URI server) throws Exception {
        // HTTP-klienten gemmer automatisk sessionscookien til WebSocket-handshaket.
        var response = client.getHttpClient().newRequest(server.resolve("/csrf"))
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        if (response.getStatus() != 200) {
            throw new IllegalStateException("Kunne ikke hente CSRF-token: HTTP " + response.getStatus());
        }

        return json.readTree(response.getContentAsString()).required("token").asText();
    }

    private void openWebSocket(URI server, String token) throws Exception {
        ClientUpgradeRequest upgrade = new ClientUpgradeRequest();
        upgrade.setHeader("Origin", "https://" + server.getRawAuthority());
        upgrade.setHeader("X-CSRF-TOKEN", token);

        URI socketUri = URI.create("wss://" + server.getRawAuthority() + "/ws/chat");
        session = client.connect(this, socketUri, upgrade).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    // Afsendelse af forespørgsler

    private JsonNode request(String type, Map<String, String> payload) throws Exception {
        String requestId = UUID.randomUUID().toString();
        CompletableFuture<JsonNode> result = new CompletableFuture<>();
        pendingRequests.put(requestId, result);
        try {
            session.sendText(json.writeValueAsString(Map.of(
                    "type", type, "requestId", requestId, "payload", payload)),
                    Callback.from(() -> {}, result::completeExceptionally));
            return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            pendingRequests.remove(requestId);
        }
    }

    // WebSocket-hændelser

    @Override
    public void onWebSocketText(String text) {
        try {
            JsonNode response = json.readTree(text);
            String type = response.path("type").asText();
            String requestId = response.path("requestId").asText();
            JsonNode payload = response.path("payload");
            CompletableFuture<JsonNode> result = pendingRequests.get(requestId);

            if ("error".equals(type)) {
                handleErrorResponse(payload, result);
                return;
            }

            if ("chatMessage".equals(type)) {
                onMessage.accept(payload);
            }

            // Giv svaret til den forespørgsel, der venter på dette requestId.
            if (result != null) {
                result.complete(payload);
            }
        } catch (Exception exception) {
            onWebSocketError(exception);
        }
    }

    @Override
    public void onWebSocketError(Throwable error) {
        failPendingRequests(error);
        if (!closing) {
            onError.accept("Chatforbindelsen fejlede: " + error.getMessage());
        }
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        failPendingRequests(new IllegalStateException("Forbindelsen blev lukket: " + status + " " + reason));
        if (!closing) {
            onError.accept("Forbindelsen er lukket (" + status + ").");
        }
    }

    // Hjælpemetoder til fejl

    private void handleErrorResponse(JsonNode payload, CompletableFuture<JsonNode> result) {
        String error = payload.path("code").asText() + ": " + payload.path("message").asText();
        if (result != null) {
            result.completeExceptionally(new IllegalStateException(error));
        } else {
            onError.accept(error);
        }
    }

    private void failPendingRequests(Throwable error) {
        pendingRequests.values().forEach(future -> future.completeExceptionally(error));
    }

    // Oprydning og nedlukning

    @Override
    public void close() throws Exception {
        closing = true;
        if (session != null) {
            session.close();
        }
        client.stop();
    }
}

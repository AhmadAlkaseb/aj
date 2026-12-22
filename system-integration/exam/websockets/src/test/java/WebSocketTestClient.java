import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.builder.ResponseBuilder;
import io.restassured.response.ValidatableResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.websocket.api.Callback;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.client.ClientUpgradeRequest;
import org.eclipse.jetty.websocket.client.WebSocketClient;

import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.equalTo;

// Kun en testklient: starter ingen server, bruger ingen mocks og sletter ingen data.
// Sender samme JSON-beskeder som terminaleksemplet i README.
public final class WebSocketTestClient implements AutoCloseable, Session.Listener.AutoDemanding {
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private final URI server;
    private final WebSocketClient client;
    private Session session;
    private String connectedEndpoint;

    WebSocketTestClient(URI server) {
        this.server = server;
        var tls = new SslContextFactory.Client();
        tls.setTrustStorePath(Path.of(System.getenv().getOrDefault(
                "SSL_KEY_STORE", "certs/localhost.p12").replaceFirst("^file:", "")).toAbsolutePath().toString());
        tls.setTrustStorePassword(System.getenv().getOrDefault("SSL_KEY_STORE_PASSWORD", "local_dev_password"));
        tls.setTrustStoreType("PKCS12");
        var http = new HttpClient();
        http.setSslContextFactory(tls);
        client = new WebSocketClient(http);
    }

    ValidatableResponse callEndpoint(String endpoint, String operation, Map<String, String> body) throws Exception {
        if (session == null) connect(endpoint);
        if (!endpoint.equals(connectedEndpoint)) {
            throw new IllegalArgumentException("Denne forbindelse er åbnet til " + connectedEndpoint);
        }
        return send(operation, body);
    }

    private void connect(String endpoint) throws Exception {
        client.start();
        // GET /csrf: Samme HTTP-klient beholder sessionscookien til handshaket.
        var csrf = client.getHttpClient().newRequest(server.resolve("/csrf"))
                .timeout(10, TimeUnit.SECONDS).send();
        if (csrf.getStatus() != 200) throw new IllegalStateException("GET /csrf gav HTTP " + csrf.getStatus());
        String token = json.readTree(csrf.getContentAsString()).required("token").asText();

        // GET endpoint med WebSocket Upgrade. Der bruges ikke POST til chatoperationerne.
        var upgrade = new ClientUpgradeRequest();
        upgrade.setHeader("Origin", "https://" + server.getRawAuthority());
        session = client.connect(this, URI.create("wss://" + server.getRawAuthority() + endpoint), upgrade)
                .get(10, TimeUnit.SECONDS);
        connectedEndpoint = endpoint;
        if (!"GET".equals(session.getUpgradeRequest().getMethod())
                || session.getUpgradeResponse().getStatusCode() != 101) {
            throw new IllegalStateException("Forventede GET med HTTP 101 Switching Protocols");
        }
        send("authenticate", Map.of("token", token)).body("type", equalTo("authenticated"));
    }

    private ValidatableResponse send(String operation, Map<String, String> body) throws Exception {
        String id = UUID.randomUUID().toString();
        var response = new CompletableFuture<String>();
        pending.put(id, response);
        try {
            session.sendText(json.writeValueAsString(Map.of(
                    "type", operation, "requestId", id, "payload", body)),
                    Callback.from(() -> {}, response::completeExceptionally));
            // Matcherne kontrollerer en WebSocket-besked, ikke en HTTP-statuskode.
            return new ResponseBuilder().setContentType("application/json")
                    .setBody(response.get(10, TimeUnit.SECONDS)).build().then();
        } finally {
            pending.remove(id);
        }
    }

    @Override
    public void onWebSocketText(String message) {
        try {
            var response = pending.get(json.readTree(message).path("requestId").asText());
            if (response != null) response.complete(message);
        } catch (Exception error) {
            onWebSocketError(error);
        }
    }

    @Override
    public void onWebSocketError(Throwable error) {
        pending.values().forEach(response -> response.completeExceptionally(error));
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        onWebSocketError(new IllegalStateException("WebSocket lukket: " + status + " " + reason));
    }

    @Override
    public void close() throws Exception {
        try {
            if (session != null) session.close();
        } finally {
            client.stop();
        }
    }
}

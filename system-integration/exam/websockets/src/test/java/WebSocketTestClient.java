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

public final class WebSocketTestClient implements AutoCloseable, Session.Listener.AutoDemanding {
    private static final int TIMEOUT_SECONDS = 10;

    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, CompletableFuture<String>> pendingRequests = new ConcurrentHashMap<>();
    private final URI server;
    private final WebSocketClient client;
    private Session session;
    private String connectedEndpoint;

    WebSocketTestClient(URI server) {
        this.server = server;
        client = createWebSocketClient();
    }

    // Kald af chatoperationer

    ValidatableResponse callEndpoint(String endpoint, String operation, Map<String, String> payload) throws Exception {
        if (session == null) {
            connect(endpoint);
        }
        if (!endpoint.equals(connectedEndpoint)) {
            throw new IllegalArgumentException("Denne forbindelse er åbnet til " + connectedEndpoint);
        }
        return send(operation, payload);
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

    private void connect(String endpoint) throws Exception {
        client.start();
        String token = fetchCsrfToken();
        openWebSocket(endpoint);
        verifyHandshake();

        // Kontroller, at serveren godkender tokenet, før testen sender chatoperationer.
        send("authenticate", Map.of("token", token)).body("type", equalTo("authenticated"));
    }

    private String fetchCsrfToken() throws Exception {
        // Samme HTTP-klient beholder sessionscookien til WebSocket-handshaket.
        var response = client.getHttpClient().newRequest(server.resolve("/csrf"))
                .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .send();

        if (response.getStatus() != 200) {
            throw new IllegalStateException("GET /csrf gav HTTP " + response.getStatus());
        }
        return json.readTree(response.getContentAsString()).required("token").asText();
    }

    private void openWebSocket(String endpoint) throws Exception {
        ClientUpgradeRequest upgrade = new ClientUpgradeRequest();
        upgrade.setHeader("Origin", "https://" + server.getRawAuthority());

        URI socketUri = URI.create("wss://" + server.getRawAuthority() + endpoint);
        session = client.connect(this, socketUri, upgrade).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        connectedEndpoint = endpoint;
    }

    private void verifyHandshake() {
        // WebSocket åbnes med GET og HTTP 101, ikke med POST.
        if (!"GET".equals(session.getUpgradeRequest().getMethod())
                || session.getUpgradeResponse().getStatusCode() != 101) {
            throw new IllegalStateException("Forventede GET med HTTP 101 Switching Protocols");
        }
    }

    // Afsendelse af forespørgsler og klargøring af testsvar

    private ValidatableResponse send(String operation, Map<String, String> payload) throws Exception {
        String requestId = UUID.randomUUID().toString();
        var response = new CompletableFuture<String>();
        pendingRequests.put(requestId, response);
        try {
            session.sendText(json.writeValueAsString(Map.of(
                    "type", operation, "requestId", requestId, "payload", payload)),
                    Callback.from(() -> {}, response::completeExceptionally));
            // Matcherne kontrollerer en WebSocket-besked, ikke en HTTP-statuskode.
            return new ResponseBuilder().setContentType("application/json")
                    .setBody(response.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).build().then();
        } finally {
            pendingRequests.remove(requestId);
        }
    }

    // WebSocket-hændelser

    @Override
    public void onWebSocketText(String message) {
        try {
            String requestId = json.readTree(message).path("requestId").asText();
            CompletableFuture<String> response = pendingRequests.get(requestId);
            // Kun svaret med det rigtige requestId afslutter den ventende forespørgsel.
            if (response != null) {
                response.complete(message);
            }
        } catch (Exception error) {
            onWebSocketError(error);
        }
    }

    @Override
    public void onWebSocketError(Throwable error) {
        pendingRequests.values().forEach(response -> response.completeExceptionally(error));
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        onWebSocketError(new IllegalStateException("WebSocket lukket: " + status + " " + reason));
    }

    // Oprydning og nedlukning

    @Override
    public void close() throws Exception {
        try {
            if (session != null) {
                session.close();
            }
        } finally {
            client.stop();
        }
    }
}

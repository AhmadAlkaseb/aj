package app.chat.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.builder.ResponseBuilder;
import io.restassured.response.ValidatableResponse;
import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.websocket.api.Callback;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.client.ClientUpgradeRequest;
import org.eclipse.jetty.websocket.client.WebSocketClient;

// Bevarer sessionscookien og samler WebSocket-svar fra Jettys baggrundstråd.
public final class TestWebSocket implements AutoCloseable, Session.Listener.AutoDemanding {
    private final ObjectMapper json = new ObjectMapper();
    
    // Jetty lægger beskeder i køen, så testtråden kan hente dem, når de ankommer.
    private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>();

    // Signalerer, når Jetty har bekræftet, at forbindelsen er lukket.
    private final CompletableFuture<Integer> closed = new CompletableFuture<>();
    private final URI server;
    private final WebSocketClient client;
    private Session session;
    private String token;

    public TestWebSocket(URI server) {
        this.server = server;
        // Stol på projektets lokale certifikat; kontrollen af værtsnavnet bevares.
        SslContextFactory.Client tls = new SslContextFactory.Client();
        tls.setTrustStorePath(Path.of(System.getenv().getOrDefault(
                "SSL_KEY_STORE", "certs/localhost.p12").replaceFirst("^file:", "")).toAbsolutePath().toString());
        tls.setTrustStorePassword(System.getenv().getOrDefault("SSL_KEY_STORE_PASSWORD", "local_dev_password"));
        tls.setTrustStoreType("PKCS12");

        // Samme HTTP-klient bruges til /csrf og WebSocket, så sessionscookien følger med.
        HttpClient http = new HttpClient();
        http.setSslContextFactory(tls);
        client = new WebSocketClient(http);
    }

    public void connect(String path) throws Exception {
        client.start();

        // Hent tokenet og opret HTTP-sessionen før WebSocket-handshaket.
        var response = client.getHttpClient().newRequest(server.resolve("/csrf"))
                .timeout(10, TimeUnit.SECONDS).send();
        token = json.readTree(response.getContentAsString()).required("token").asText();

        // Jetty sender GET med Upgrade-headere for at åbne WebSocket over HTTP/1.1.
        ClientUpgradeRequest request = new ClientUpgradeRequest();
        request.setHeader("Origin", "https://localhost");
        session = client.connect(this, URI.create("wss://" + server.getRawAuthority() + path), request)
                .get(10, TimeUnit.SECONDS);
    }

    // Giver testen adgang til handshakets metode, HTTP-version og statuskode.
    public String method() {
        return session.getUpgradeRequest().getMethod();
    }

    public String httpVersion() {
        return session.getUpgradeRequest().getHttpVersion();
    }

    public int handshakeStatus() {
        return session.getUpgradeResponse().getStatusCode();
    }

    // Bruges til at kontrollere, at serveren stadig holder forbindelsen åben.
    public boolean isOpen() {
        return session.isOpen();
    }

    public ValidatableResponse authenticate(String requestId) throws Exception {
        // Send tokenet som første besked. requestId kobler svaret til denne forespørgsel.
        return request("authenticate", requestId, Map.of("token", token));
    }

    // Sender en operation og gør JSON-svaret klar til testens body-matchere.
    public ValidatableResponse request(String type, String requestId, Map<String, ?> payload) throws Exception {
        Callback.Completable sent = new Callback.Completable();
        session.sendText(json.writeValueAsString(Map.of(
                "type", type, "requestId", requestId, "payload", payload)),
                sent);

        // Vent på afsendelsen og derefter på serverens svar, begge med en tidsgrænse.
        sent.get(10, TimeUnit.SECONDS);
        String message = messages.poll(10, TimeUnit.SECONDS);
        if (message == null) throw new IllegalStateException("Intet WebSocket-svar inden for 10 sekunder");
        
        // JSON-matchere til den modtagne besked; dette er ikke et HTTP-svar.
        return new ResponseBuilder().setContentType("application/json").setBody(message).build().then();
    }

    // Afvent serverens lukning, så testen ikke afhænger af baggrundstrådens timing.
    public int awaitCloseCode() throws Exception {
        return closed.get(10, TimeUnit.SECONDS);
    }

    @Override
    public void onWebSocketText(String message) {
        // Jetty kalder metoden på sin baggrundstråd, når en hel tekstbesked er modtaget.
        messages.add(message);
    }

    @Override
    public void onWebSocketClose(int status, String reason) {
        // Frigiver ventetiden i close(), når lukningen er bekræftet.
        closed.complete(status);
    }

    @Override
    public void close() throws Exception {
        // Luk WebSocket pænt, og stop altid Jetty-klientens forbindelser og tråde bagefter.
        try {
            if (session != null) {
                session.close();
                awaitCloseCode();
            }
        } finally {
            client.stop();
        }
    }
}

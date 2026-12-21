package p6_client;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

// Henter session og CSRF-token automatisk. Ingen loginoplysninger er nødvendige.
public final class SessionClient implements AutoCloseable {
    public record Session(String sessionId, String csrfToken) { }

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
            .connectTimeout(Duration.ofSeconds(10)).build();
    private final URI baseUrl;
    private Session session;

    public SessionClient(URI baseUrl) { this.baseUrl = baseUrl; }

    public Session openSession() throws IOException, InterruptedException {
        var response = http.send(HttpRequest.newBuilder(baseUrl.resolve("/csrf"))
                .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Kunne ikke hente session og CSRF-token");
        var body = json.readTree(response.body());
        session = new Session(body.get("sessionId").asText(), body.get("token").asText());
        return session;
    }

    @Override
    public void close() throws IOException, InterruptedException {
        if (session == null) return;
        // Luk HTTP-sessionen, når klienten er færdig. Behold cookie og CSRF-token til dette kald.
        var response = http.send(HttpRequest.newBuilder(baseUrl.resolve("/csrf"))
                .timeout(Duration.ofSeconds(10)).header("X-CSRF-TOKEN", session.csrfToken())
                .DELETE().build(), HttpResponse.BodyHandlers.discarding());
        // En allerede udløbet session kan blive afvist af CSRF-kontrollen.
        if (response.statusCode() != 204 && response.statusCode() != 403) {
            throw new IOException("Kunne ikke lukke sessionen (HTTP " + response.statusCode() + ")");
        }
        session = null;
    }
}

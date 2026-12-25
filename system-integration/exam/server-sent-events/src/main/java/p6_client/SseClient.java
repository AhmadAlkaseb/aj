package p6_client;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Consumer;

// Henter session og CSRF-token, opretter abonnementet og holder SSE-forbindelsen åben.
public final class SseClient implements AutoCloseable {
    public record Event(String name, String data) { }

    private final URI server;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
            .connectTimeout(Duration.ofSeconds(5)).build();
    private volatile boolean closed;
    private volatile InputStream stream;

    public SseClient(URI server) { this.server = server; }

    public void listen(Consumer<Event> listener) throws InterruptedException {
        while (!closed && !Thread.currentThread().isInterrupted()) {
            try {
                String subscription = createSubscription();
                readStream(subscription, listener);
            } catch (IOException error) {
                if (!closed) System.err.println("SSE-forbindelsen fejlede: " + error.getMessage());
            }
            if (!closed) {
                System.err.println("Genforbinder om to sekunder...");
                Thread.sleep(2000);
            }
        }
    }

    private String createSubscription() throws IOException, InterruptedException {
        // 1. GET opretter sessionen; cookiebeholderen gemmer automatisk sessionscookien.
        var csrf = http.send(HttpRequest.newBuilder(server.resolve("/csrf"))
                .timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (csrf.statusCode() != 200) throw new IOException("GET /csrf gav HTTP " + csrf.statusCode());
        var token = json.readTree(csrf.body());

        // 2. POST opretter abonnementet. Token og cookie skal høre til samme session.
        var subscription = http.send(HttpRequest.newBuilder(server.resolve("/api/rooms/subscriptions"))
                .timeout(Duration.ofSeconds(5))
                .header(token.required("headerName").asText(), token.required("token").asText())
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        if (subscription.statusCode() != 201 && subscription.statusCode() != 200) {
            throw new IOException("POST /api/rooms/subscriptions gav HTTP " + subscription.statusCode());
        }
        return json.readTree(subscription.body()).required("subscriptionId").asText();
    }

    private void readStream(String subscription, Consumer<Event> listener) throws IOException, InterruptedException {
        // 3. Åbn én GET-forbindelse, som serveren kan sende flere events over.
        String path = "/api/rooms/events?subscriptionId=" + URLEncoder.encode(subscription, StandardCharsets.UTF_8);
        var response = http.send(HttpRequest.newBuilder(server.resolve(path))
                .header("Accept", "text/event-stream").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            stream = body;
            if (response.statusCode() != 200) throw new IOException("SSE gav HTTP " + response.statusCode());
            if (!response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream")) {
                throw new IOException("Svaret er ikke en SSE-strøm");
            }
            var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
            Event event;
            while (!closed && (event = readEvent(reader)) != null) listener.accept(event);
        } finally {
            stream = null;
        }
    }

    private Event readEvent(BufferedReader reader) throws IOException {
        String name = "message";
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            // En tom linje afslutter eventet. Kommentarer og øvrige SSE-felter ignoreres.
            if (line.isEmpty() && !data.isEmpty()) return new Event(name, data.substring(0, data.length() - 1));
            if (line.isEmpty()) { name = "message"; continue; }
            int colon = line.indexOf(':');
            String field = colon < 0 ? line : line.substring(0, colon);
            String value = colon < 0 ? "" : line.substring(colon + 1);
            if (value.startsWith(" ")) value = value.substring(1);
            if ("event".equals(field)) name = value;
            if ("data".equals(field)) data.append(value).append('\n');
        }
        return null;
    }

    @Override
    public void close() {
        closed = true;
        InputStream active = stream;
        if (active != null) {
            try { active.close(); } catch (IOException ignored) { }
        }
    }
}

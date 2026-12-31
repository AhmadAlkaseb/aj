package p6_client;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public final class SseClient implements AutoCloseable {
    // Indeholder en modtaget SSE-event: name er eventens navn (fx "rooms"), og data er indholdet som tekst (her JSON).
    public record Event(String name, String data) { }

    // Serverens basisadresse, fx http://localhost:8081, som endpoint-stierne sættes sammen med.
    private final URI server;

    // Læser JSON-svar fra serveren, så klienten kan hente CSRF-token og abonnements-id.
    private final ObjectMapper json = new ObjectMapper();

    // Sender HTTP-kald og genbruger sessionscookien, så alle kald tilhører samme session.
    private final HttpClient http = HttpClient.newBuilder()

            // Gem cookies i hukommelsen, og acceptér kun cookies, hvis domæne passer til serveren, der sender dem.
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))

            // Vent højst fem sekunder på at oprette en ny forbindelse. Det begrænser ikke SSE-strømmens levetid.
            .connectTimeout(Duration.ofSeconds(5))

            // Opret HTTP-klienten med indstillingerne ovenfor.
            .build();
            
    // Angiver, om klienten er lukket. volatile gør ændringer fra shutdown-tråden synlige for lyttetråden.
    private volatile boolean closed;

    // Den aktive SSE-strøm. volatile gør referencen synlig på tværs af tråde, så shutdown-tråden kan lukke den.
    private volatile InputStream stream;

    // ------------------ Start og genforbindelse ------------------
    // Rækkefølge: hent session og CSRF-token -> opret abonnement -> tilslut SSE -> læs events.
    // Ved afbrudt forbindelse forsøges igen efter to sekunder.
    public void listen(Consumer<Event> listener) throws InterruptedException {
        while (!closed && !Thread.currentThread().isInterrupted()) {
            try {
                // Trin 1-2: Hent session og CSRF-token, og opret abonnementet.
                String subscriptionId = createSubscription();

                // Trin 3-4: Tilslut SSE-forbindelsen, og læs de indkommende events.
                readStream(subscriptionId, listener);
            } catch (IOException error) {
                if (!closed) {
                    System.err.println("SSE-forbindelsen fejlede: " + error.getMessage());
                }
            }
            if (!closed) {
                System.err.println("Genforbinder om to sekunder...");
                Thread.sleep(2000);
            }
        }
    }

    // ------------------ Trin 1-2: Forbered og opret abonnement ------------------
    private String createSubscription() throws IOException, InterruptedException {
        // ------------------ Trin 1: Hent session og CSRF-token ------------------
        // 1. GET opretter sessionen; cookiebeholderen gemmer automatisk sessionscookien.
        var csrfRequest = HttpRequest.newBuilder(server.resolve("/csrf"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        var csrf = http.send(csrfRequest, HttpResponse.BodyHandlers.ofString());

        if (csrf.statusCode() != 200) {
            throw new IOException("GET /csrf gav HTTP " + csrf.statusCode());
        }

        var token = json.readTree(csrf.body());

        // ------------------ Trin 2: Opret abonnement ------------------
        // POST opretter abonnementet. Token og cookie skal høre til samme session.
        var subscriptionRequest = HttpRequest.newBuilder(server.resolve("/api/rooms/subscriptions"))
                .timeout(Duration.ofSeconds(5))
                .header(token.required("headerName").asText(), token.required("token").asText())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        var subscription = http.send(subscriptionRequest, HttpResponse.BodyHandlers.ofString());

        if (subscription.statusCode() != 201 && subscription.statusCode() != 200) {
            throw new IOException("POST /api/rooms/subscriptions gav HTTP " + subscription.statusCode());
        }

        return json.readTree(subscription.body()).required("subscriptionId").asText();
    }

    // ------------------ Trin 3: Tilslut SSE-forbindelsen ------------------
    private void readStream(String subscriptionId, Consumer<Event> listener) throws IOException, InterruptedException {
        // 3. Åbn én GET-forbindelse, som serveren kan sende flere events over.
        String path = "/api/rooms/events?subscriptionId=" + URLEncoder.encode(subscriptionId, StandardCharsets.UTF_8);

        var request = HttpRequest.newBuilder(server.resolve(path))
                .header("Accept", "text/event-stream")
                .GET()
                .build();

        var response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());

        try (InputStream body = response.body()) {
            stream = body;

            if (response.statusCode() != 200) {
                throw new IOException("SSE gav HTTP " + response.statusCode());
            }

            if (!response.headers().firstValue("Content-Type").orElse("").startsWith("text/event-stream")) {
                throw new IOException("Svaret er ikke en SSE-strøm");
            }

            // ------------------ Trin 4: Modtag og videregiv events ------------------
            var reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
            Event event;

            // Læs én event ad gangen, og giv den videre til callbacken fra Client.java.
            while (!closed && (event = readEvent(reader)) != null) {
                listener.accept(event);
            }

        } finally {
            stream = null;
        }
    }

    // ------------------ Trin 4: Læs én event fra strømmen ------------------
    // Saml SSE-linjerne til én event. null betyder, at serveren har lukket strømmen.
    private Event readEvent(BufferedReader reader) throws IOException {
        String name = "message";
        StringBuilder data = new StringBuilder();
        String line;

        while ((line = reader.readLine()) != null) {

            // En tom linje afslutter eventet. Fjern det sidste linjeskift fra de samlede data.
            if (line.isEmpty()) {
                if (!data.isEmpty()) {
                    // Opret eventen med navn og data, hvor det sidste tilføjede linjeskift er fjernet.
                    return new Event(name, data.substring(0, data.length() - 1));
                }
                name = "message";
                continue;
            }

            // Del fx "event: rooms" i feltnavnet "event" og værdien "rooms".
            int colon = line.indexOf(':');
            String field = colon < 0 ? line : line.substring(0, colon);
            String value = colon < 0 ? "" : line.substring(colon + 1);

            if (value.startsWith(" ")) {
                value = value.substring(1);
            }

            // Kun event og data bruges. Kommentarer (keep-alive) og øvrige felter ignoreres.
            switch (field) {
                case "event" -> name = value;
                case "data" -> data.append(value).append('\n');
            }
        }
        return null;
    }

    // ------------------ Afslut klienten og luk forbindelsen ------------------
    @Override
    public void close() {
        closed = true;

        // Luk strømmen, så en blokerende læsning af events kan afsluttes.
        InputStream active = stream;

        if (active != null) {
            try {
                active.close();
                
            } catch (IOException ignored) {
                // Klienten er allerede ved at lukke; der skal ikke forsøges genforbindelse.
            }
        }
    }
}

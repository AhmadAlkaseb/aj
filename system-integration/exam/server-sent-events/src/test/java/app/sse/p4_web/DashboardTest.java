package app.sse.p4_web;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DashboardTest {
    // Forbindelsen bruges af én test ad gangen.
    private HttpURLConnection connection;

    @Test
    void dashboardVises() throws Exception {
        // Given: Vi vil åbne dashboardet.
        connect("/", "GET");

        // When: Vi henter siden.
        int status = connection.getResponseCode();
        // Læs sidens HTML som tekst med danske tegn.
        String html = new String(connection.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // Then: Siden findes og viser den rigtige overskrift.
        assertEquals(200, status);
        assertTrue(html.contains("Oprettede chatrum"));
    }

    @Test
    void sseSenderOpdateringer() throws Exception {
        // Given: Vi vil modtage chatrum via SSE.
        connect("/api/rooms/events", "GET");

        // When: Vi åbner forbindelsen og læser to events.
        int status = connection.getResponseCode();

        // Læs strømmen linje for linje. Den lukkes automatisk efter try-blokken.
        try (var reader = new BufferedReader(new InputStreamReader(
                connection.getInputStream(), StandardCharsets.UTF_8))) {
            String firstEvent = readEvent(reader);
            // Næste event kommer via den samme åbne forbindelse.
            String secondEvent = readEvent(reader);

            // Then: Begge events indeholder en liste af chatrum.
            assertEquals(200, status);

            // Kontrollér, at svaret er en SSE-strøm.
            assertTrue(connection.getContentType().startsWith("text/event-stream"));

            // event: er eventets navn, og data:[ er starten på listen.
            assertTrue(firstEvent.contains("event:rooms"));
            assertTrue(firstEvent.contains("data:["));
            assertTrue(secondEvent.contains("event:rooms"));
            assertTrue(secondEvent.contains("data:["));
        }
    }

    @Test
    void postUdenTokenAfvises() throws Exception {
        // Given: Vi sender POST uden CSRF-token.
        connect("/api/rooms/events", "POST");

        // When: Serveren modtager kaldet.
        int status = connection.getResponseCode();

        // Then: Adgang afvises.
        // 403 betyder, at serveren nægter adgang.
        assertEquals(403, status);
    }

    @Test
    void postMedForkertTokenAfvises() throws Exception {
        // Given: Vi sender POST med et forkert CSRF-token.
        connect("/api/rooms/events", "POST");

        // Send bevidst et forkert token i HTTP-headeren.
        connection.setRequestProperty("X-CSRF-TOKEN", "forkert-token");

        // When: Serveren modtager kaldet.
        int status = connection.getResponseCode();

        // Then: Adgang afvises.
        assertEquals(403, status);
    }

    // Klargør et kald til det program, du selv har startet.
    private void connect(String path, String method) throws Exception {
        connection = (HttpURLConnection) URI.create("http://localhost:8081" + path).toURL().openConnection();
        connection.setRequestMethod(method);

        // Vent højst fem sekunder på forbindelse og data.
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);

        // Kontrollér serverens svar uden at følge en omdirigering.
        connection.setInstanceFollowRedirects(false);
    }

    // En SSE-event slutter med en tom linje.
    private String readEvent(BufferedReader reader) throws Exception {
        String event = "";
        String line;
        
        // Saml linjerne indtil en tom linje eller slutningen af strømmen.
        while ((line = reader.readLine()) != null && !line.isEmpty()) {
            event += line + "\n";
        }
        return event;
    }

    // JUnit lukker forbindelsen efter hver test, også hvis testen fejler.
    @AfterEach
    void disconnect() {
        if (connection != null) connection.disconnect();
    }
}

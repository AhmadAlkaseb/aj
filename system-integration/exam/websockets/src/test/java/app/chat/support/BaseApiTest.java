package app.chat.support;

import app.chat.p1_database.ChatRepository;
import app.chat.p5_client.ChatClient;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import java.net.URI;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;

import static org.mockito.Mockito.when;

// Starter serveren på en ledig port. Databasen er en mock og kræver ikke PostgreSQL.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test") // Indlæser testindstillinger fra application-test.yml.

public abstract class BaseApiTest {
    // Spring indsætter den port, testserveren faktisk er startet på.
    @LocalServerPort
    private int port;
    
    // Erstatter databaseadgangen med en mock, hvor vi selv bestemmer svarene.
    @MockitoBean
    protected ChatRepository repository;

    private TestWebSocket socket;
    private ChatClient client;

    // Fælles adresse og JSON-format til HTTP-tests. Det lokale certifikat accepteres.
    protected RequestSpecification given() {
        return RestAssured.given().baseUri(serverAddress().toString())
                .relaxedHTTPSValidation().accept("application/json");
    }

    // Åbner en WebSocket med session og token klar til testens authenticate-kald.
    protected TestWebSocket connectWebSocket(String path) throws Exception {
        socket = new TestWebSocket(serverAddress());
        socket.connect(path);
        return socket;
    }

    // Forbinder den rigtige Java-klient, som selv henter og bekræfter sit token.
    protected ChatClient connectedClient() throws Exception {
        client = new ChatClient(message -> {}, error -> {});
        client.connect(serverAddress());
        return client;
    }

    // Forbereder mockens svar på oprettelse og opslag. Der gemmes intet i en database.
    protected UUID givenRoom(String name) {
        UUID id = UUID.randomUUID();
        when(repository.createRoom(name)).thenReturn(Map.of("room_id", id, "room_name", name));
        when(repository.roomExists(id)).thenReturn(true);
        return id;
    }

    // Lukker forbindelser efter hver test, også hvis en assertion fejler.
    @AfterEach
    void closeConnections() throws Exception {
        try {
            if (socket != null) socket.close();
        } finally {
            // Java-klienten lukkes også, hvis lukning af testens WebSocket fejler.
            if (client != null) client.close();
        }
    }

    // Bygger HTTPS-adressen med testserverens tildelte port.
    private URI serverAddress() {
        return URI.create("https://localhost:" + port);
    }
}

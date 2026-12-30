import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.*;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;

class ChatApiTest {
    private static final URI SERVER = URI.create(
            System.getenv().getOrDefault("CHAT_SERVER_URL", "https://localhost"));
            
    private WebSocketTestClient client;

    @BeforeEach
    void prepareClient() {
        client = new WebSocketTestClient(SERVER);
    }

    @AfterEach
    void closeClient() throws Exception {
        // Kun testens klient lukkes. Applikationen og databasen fortsætter.
        client.close();
    }

    // ------------------------------ Positive tests ------------------------------

    @Test
    @DisplayName("WebSocket /ws/chat — createRoom opretter et rum.")
    void shouldCreateRoom() throws Exception {
        // Given
        String name = uniqueRoomName();

        // When / Then: Send JSON-operationen createRoom, og kontrollér JSON-svaret.
        callEndpoint("/ws/chat", "createRoom", Map.of("room_name", name))
                .body("type", equalTo("roomCreated"))
                .body("payload.room_id", matchesPattern("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
                .body("payload.room_name", equalTo(name))
                .body("payload.created_at", greaterThan(0));
    }

    @Test
    @DisplayName("WebSocket /ws/chat — joinRoom tilslutter et eksisterende rum.")
    void shouldJoinRoom() throws Exception {
        // Given
        String roomId = callEndpoint("/ws/chat", "createRoom", Map.of("room_name", uniqueRoomName()))
                .body("type", equalTo("roomCreated")).extract().path("payload.room_id");

        // When / Then
        callEndpoint("/ws/chat", "joinRoom", Map.of("room_id", roomId))
                .body("type", equalTo("roomJoined"))
                .body("payload.room_id", equalTo(roomId));
    }

    @Test
    @DisplayName("WebSocket /ws/chat — chat sender og modtager en besked.")
    void shouldSendAndReceiveMessage() throws Exception {
        // Given
        String roomId = callEndpoint("/ws/chat", "createRoom", Map.of("room_name", uniqueRoomName()))
                .body("type", equalTo("roomCreated")).extract().path("payload.room_id");

        // When / Then
        callEndpoint("/ws/chat", "chat", Map.of(
                "room_id", roomId, "sender", "Testbruger", "content", "Hej fra API-testen"))
                .body("type", equalTo("chatMessage"))
                .body("payload.room_id", equalTo(roomId))
                .body("payload.sender", equalTo("Testbruger"))
                .body("payload.content", equalTo("Hej fra API-testen"))
                .body("payload.sent_at", greaterThan(0));
    }

    // ------------------------------ Negative tests ------------------------------

    @Test
    @DisplayName("WebSocket /ws/chat — createRoom afviser ugyldige navne.")
    void shouldRejectInvalidRoomNames() throws Exception {
        // Given
        for (String name : List.of("", " ", "a".repeat(101), "<script>", "Rum\u0001")) {
            // When / Then
            callEndpoint("/ws/chat", "createRoom", Map.of("room_name", name))
                    .body("type", equalTo("error"))
                    .body("payload.code", equalTo("INVALID_ARGUMENT"));
        }
    }

    @Test
    @DisplayName("WebSocket /ws/chat — createRoom afviser et eksisterende navn.")
    void shouldRejectDuplicateRoomName() throws Exception {
        // Given
        String name = uniqueRoomName();
        callEndpoint("/ws/chat", "createRoom", Map.of("room_name", name))
                .body("type", equalTo("roomCreated"));

        // When / Then
        callEndpoint("/ws/chat", "createRoom", Map.of("room_name", name))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("ALREADY_EXISTS"));
    }

    @Test
    @DisplayName("WebSocket /ws/chat — joinRoom afviser ugyldige og ukendte rum-id'er.")
    void shouldRejectInvalidAndUnknownRooms() throws Exception {
        // Given / When / Then
        callEndpoint("/ws/chat", "joinRoom", Map.of("room_id", "ikke-et-uuid"))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"));

        callEndpoint("/ws/chat", "joinRoom", Map.of("room_id", UUID.randomUUID().toString()))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("NOT_FOUND"));
    }

    @Test
    @DisplayName("WebSocket /ws/chat — chat afviser ugyldige beskeder og afsendernavne.")
    void shouldRejectInvalidMessages() throws Exception {
        // Given
        String roomId = callEndpoint("/ws/chat", "createRoom", Map.of("room_name", uniqueRoomName()))
                .body("type", equalTo("roomCreated")).extract().path("payload.room_id");

        for (String content : List.of("", " ", "a".repeat(2001), "<script>", "Hej\u0001")) {
            // When / Then
            callEndpoint("/ws/chat", "chat", Map.of("room_id", roomId, "sender", "Test", "content", content))
                    .body("type", equalTo("error"))
                    .body("payload.code", equalTo("INVALID_ARGUMENT"));
        }
        for (String sender : List.of("", " ", "a".repeat(81), "<b>Test</b>")) {
            // When / Then
            callEndpoint("/ws/chat", "chat", Map.of("room_id", roomId, "sender", sender, "content", "Hej"))
                    .body("type", equalTo("error"))
                    .body("payload.code", equalTo("INVALID_ARGUMENT"));
        }
    }

    // ------------------------------ Hjælpemetoder ------------------------------

    // endpoint er WebSocket-adressen; operation er JSON-feltet type, ikke en HTTP-metode.
    private ValidatableResponse callEndpoint(String endpoint, String operation, Map<String, String> body)
            throws Exception {
        return client.callEndpoint(endpoint, operation, body);
    }

    private String uniqueRoomName() {
        return "api-test-" + UUID.randomUUID();
    }
}

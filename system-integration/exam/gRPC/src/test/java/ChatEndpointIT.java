import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.hamcrest.Matchers.*;

// Start serveren først
class ChatEndpointIT {
    private static String sessionId;
    private static String csrfToken;
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeAll
    static void fetchSession() {
        Response session = http().accept(ContentType.JSON)
                .when().get("/csrf")
                .then().statusCode(200)
                .body("sessionId", not(blankOrNullString()))
                .body("token", not(blankOrNullString()))
                .extract().response();
        sessionId = session.path("sessionId");
        csrfToken = session.path("token");
    }

    // Positive

    @Test
    @DisplayName("Et gyldigt chatrum oprettes med id, navn og tidspunkt.")
    void shouldCreateRoom() throws Exception {
        String name = uniqueRoomName();

        callEndpoint("chat.ChatService/CreateRoom", Map.of("roomName", name))
                .statusCode("OK")
                // Kontrollér UUID-formatet: hexadecimale tegn (0-9, a-f) i grupper på 8-4-4-4-12, adskilt af bindestreger.
                .body("roomId", matchesPattern("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
                .body("roomName", equalTo(name))
                .body("createdAt", greaterThan(0));
    }

    @Test
    @DisplayName("En gyldig besked modtages i det oprettede chatrum.")
    void shouldSendMessageToRoom() throws Exception {
        String roomId = callEndpoint("chat.ChatService/CreateRoom",
                Map.of("roomName", uniqueRoomName()))
                .statusCode("OK").string("roomId");

        // Chat sender én besked og lukker inputsiden. Serverens svar kontrolleres.
        // Testen kontrollerer ikke en vedvarende chat mellem flere deltagere.
        callEndpoint("chat.ChatService/Chat", Map.of(
                "roomId", roomId, "sender", "Testbruger", "content", "Hej fra API-testen"))
                .statusCode("OK")
                .body("roomId", equalTo(roomId))
                .body("sender", equalTo("Testbruger"))
                .body("content", equalTo("Hej fra API-testen"))
                .body("sentAt", greaterThan(0));
    }

    // Negative

    @Test
    @DisplayName("Tomme, for lange og ugyldige rumnavne afvises.")
    void shouldRejectInvalidRoomNames() throws Exception {
        for (String name : List.of("", "   ", "x".repeat(101), "<b>Rum</b>", "Rum\u0001")) {
            callEndpoint("chat.ChatService/CreateRoom", Map.of("roomName", name))
                    .statusCode("InvalidArgument");
        }
    }

    @Test
    @DisplayName("Et eksisterende rumnavn kan ikke oprettes igen.")
    void shouldRejectDuplicateRoomName() throws Exception {
        String name = uniqueRoomName();
        callEndpoint("chat.ChatService/CreateRoom", Map.of("roomName", name))
                .statusCode("OK");

        callEndpoint("chat.ChatService/CreateRoom", Map.of("roomName", name))
                .statusCode("AlreadyExists");
    }

    @Test
    @DisplayName("Ugyldigt indhold i beskeder og afsendernavne afvises.")
    void shouldRejectInvalidMessages() throws Exception {
        String roomId = callEndpoint("chat.ChatService/CreateRoom",
                Map.of("roomName", uniqueRoomName()))
                .statusCode("OK").string("roomId");

        for (String content : List.of("", "   ", "x".repeat(2001), "<script>alert(1)</script>", "Hej\u0001")) {
            callEndpoint("chat.ChatService/Chat",
                    Map.of("roomId", roomId, "sender", "Test", "content", content))
                    .statusCode("InvalidArgument");
        }
        for (String sender : List.of("", "   ", "x".repeat(81), "<b>Test</b>")) {
            callEndpoint("chat.ChatService/Chat",
                    Map.of("roomId", roomId, "sender", sender, "content", "Hej"))
                    .statusCode("InvalidArgument");
        }
    }

    @Test
    @DisplayName("Et ugyldigt rum-id afvises.")
    void shouldRejectInvalidRoomId() throws Exception {
        callEndpoint("chat.ChatService/Chat",
                Map.of("roomId", "ikke-en-uuid", "sender", "Test", "content", "Hej"))
                .statusCode("InvalidArgument");
    }

    @Test
    @DisplayName("En besked til et ukendt rum afvises.")
    void shouldRejectUnknownRoom() throws Exception {
        callEndpoint("chat.ChatService/Chat",
                Map.of("roomId", UUID.randomUUID().toString(), "sender", "Test", "content", "Hej"))
                .statusCode("NotFound");
    }

    // Hjælpemetoder

    private static RequestSpecification http() {
        return given().baseUri("http://127.0.0.1").port(Main.HTTP_PORT)
                .config(config().httpClient(httpClientConfig()
                        .setParam("http.connection.timeout", 5000)
                        .setParam("http.socket.timeout", 5000)));
    }

    // Samme endpoint, JSON-body og metadata som i README.md. Ingen Java-stubs.
    private static GrpcTestClient callEndpoint(String endpoint, Map<String, String> body)
            throws Exception {
        return GrpcTestClient.call("127.0.0.1:" + Main.GRPC_PORT,
                endpoint, JSON.writeValueAsString(body), sessionId, csrfToken);
    }

    private static String uniqueRoomName() {
        return "api-test-" + UUID.randomUUID();
    }
}

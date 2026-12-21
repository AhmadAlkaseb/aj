import app.grpc.generated.*;
import io.grpc.*;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.*;
import p5_security.csrf.CsrfSessionInterceptor;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static io.restassured.config.HttpClientConfig.httpClientConfig;
import static io.restassured.config.RestAssuredConfig.config;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ChatApiIT {
    private static ManagedChannel connection;
    private static Channel sessionChannel;

    @BeforeAll
    static void connectToRunningApplication() {
        Response session = fetchSession();
        String sessionId = session.path("sessionId");
        String csrfToken = session.path("token");
        connection = ManagedChannelBuilder.forAddress("127.0.0.1", Main.GRPC_PORT)
                .usePlaintext().build();
        sessionChannel = withSession(sessionId, csrfToken);
    }

    @AfterAll
    static void closeClientConnection() throws InterruptedException {
        // Luk kun testens klientforbindelse. Main og databasen fortsætter uændret.
        if (connection != null) connection.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
    }

    // ------------------------------ Positive branches ------------------------------

    @Test
    @DisplayName("Et gyldigt chatrum oprettes med id, navn og tidspunkt.")
    void shouldCreateRoom() {
        // Given: Et nyt rumnavn.
        String name = uniqueRoomName();

        // When: Vi opretter rummet.
        RoomResponse room = createRoom(sessionChannel, name);

        // Then: Serveren returnerer det oprettede rum.
        assertDoesNotThrow(() -> UUID.fromString(room.getRoomId()));
        assertEquals(name, room.getRoomName());
        assertTrue(room.getCreatedAt() > 0);
    }

    @Test
    @DisplayName("En gyldig besked modtages i det oprettede chatrum.")
    void shouldSendMessageToRoom() throws Exception {
        // Given: Et eksisterende rum og en gyldig besked.
        RoomResponse room = createRoom(sessionChannel, uniqueRoomName());
        var request = message(room.getRoomId(), "Testbruger", "Hej fra API-testen");

        // When: Vi sender beskeden.
        ChatMessageResponse response = sendMessage(sessionChannel, request);

        // Then: Vi modtager beskeden fra det rigtige rum.
        assertEquals(room.getRoomId(), response.getRoomId());
        assertEquals("Testbruger", response.getSender());
        assertEquals("Hej fra API-testen", response.getContent());
        assertTrue(response.getSentAt() > 0);
    }

    // ------------------------------ Negative branches ------------------------------

    @Test
    @DisplayName("Tomme, for lange og ugyldige rumnavne afvises.")
    void shouldRejectInvalidRoomNames() {
        // Given: Rumnavne med ugyldigt indhold.
        for (String name : List.of("", "   ", "x".repeat(101), "<b>Rum</b>", "Rum\u0001")) {
            // When: Vi forsøger at oprette rummet.
            Status.Code status = roomError(sessionChannel, name);

            // Then: Serveren afviser navnet.
            assertEquals(Status.Code.INVALID_ARGUMENT, status);
        }
    }

    @Test
    @DisplayName("Et eksisterende rumnavn kan ikke oprettes igen.")
    void shouldRejectDuplicateRoomName() {
        // Given: Et rum, som allerede findes.
        String name = uniqueRoomName();
        createRoom(sessionChannel, name);

        // When: Vi forsøger at oprette samme navn igen.
        Status.Code status = roomError(sessionChannel, name);

        // Then: Serveren fortæller, at rummet allerede findes.
        assertEquals(Status.Code.ALREADY_EXISTS, status);
    }

    @Test
    @DisplayName("Ugyldigt indhold i beskeder og afsendernavne afvises.")
    void shouldRejectInvalidMessages() {
        // Given: Et eksisterende rum og ugyldige beskeder.
        String roomId = createRoom(sessionChannel, uniqueRoomName()).getRoomId();
        for (String content : List.of("", "   ", "x".repeat(2001), "<script>alert(1)</script>", "Hej\u0001")) {
            // When: Vi sender ugyldigt indhold.
            Status.Code status = messageError(sessionChannel, message(roomId, "Test", content));

            // Then: Serveren afviser beskeden.
            assertEquals(Status.Code.INVALID_ARGUMENT, status);
        }
        for (String sender : List.of("", "   ", "x".repeat(81), "<b>Test</b>")) {
            // When: Vi sender med et ugyldigt afsendernavn.
            Status.Code status = messageError(sessionChannel, message(roomId, sender, "Hej"));

            // Then: Serveren afviser beskeden.
            assertEquals(Status.Code.INVALID_ARGUMENT, status);
        }
    }

    @Test
    @DisplayName("Et ugyldigt rum-id afvises.")
    void shouldRejectInvalidRoomId() {
        // Given: En besked med et rum-id, der ikke er en UUID.
        var request = message("ikke-en-uuid", "Test", "Hej");

        // When: Vi sender beskeden.
        Status.Code status = messageError(sessionChannel, request);

        // Then: Serveren afviser id'ets format.
        assertEquals(Status.Code.INVALID_ARGUMENT, status);
    }

    @Test
    @DisplayName("En besked til et ukendt rum afvises.")
    void shouldRejectUnknownRoom() {
        // Given: En besked til et rum, som ikke findes.
        var request = message(UUID.randomUUID().toString(), "Test", "Hej");

        // When: Vi sender beskeden.
        Status.Code status = messageError(sessionChannel, request);

        // Then: Serveren kan ikke finde rummet.
        assertEquals(Status.Code.NOT_FOUND, status);
    }

    // ------------------------------ Hjælpemetoder ------------------------------
    // REST Assured bruges til HTTP; gRPC-stubs bruges til rum og beskeder.
    private static RequestSpecification http() {
        return given().baseUri("http://127.0.0.1").port(Main.HTTP_PORT)
                .config(config().httpClient(httpClientConfig()
                        .setParam("http.connection.timeout", 5000)
                        .setParam("http.socket.timeout", 5000)));
    }

    private static Response fetchSession() {
        return http().when().get("/csrf").then().statusCode(200)
                .body("sessionId", not(blankOrNullString()))
                .body("token", not(blankOrNullString())).extract().response();
    }

    private static Channel withSession(String id, String token) {
        Metadata headers = new Metadata();
        if (id != null) headers.put(CsrfSessionInterceptor.SESSION_ID, id);
        if (token != null) headers.put(CsrfSessionInterceptor.CSRF_TOKEN, token);
        return ClientInterceptors.intercept(connection, MetadataUtils.newAttachHeadersInterceptor(headers));
    }

    private static RoomResponse createRoom(Channel channel, String name) {
        return ChatServiceGrpc.newBlockingStub(channel).withDeadlineAfter(5, TimeUnit.SECONDS)
                .createRoom(CreateRoomRequest.newBuilder().setRoomName(name).build());
    }

    private static String uniqueRoomName() {
        return "api-test-" + UUID.randomUUID();
    }

    private static ChatMessageRequest message(String roomId, String sender, String content) {
        return ChatMessageRequest.newBuilder().setRoomId(roomId).setSender(sender).setContent(content).build();
    }

    private static ChatMessageResponse sendMessage(Channel channel, ChatMessageRequest message) throws Exception {
        var result = new CompletableFuture<ChatMessageResponse>();
        var requests = ChatServiceGrpc.newStub(channel).withDeadlineAfter(5, TimeUnit.SECONDS)
                .chat(new StreamObserver<>() {
                    public void onNext(ChatMessageResponse response) { result.complete(response); }
                    public void onError(Throwable error) { result.completeExceptionally(error); }
                    public void onCompleted() {
                        if (!result.isDone()) result.completeExceptionally(
                                new AssertionError("Chatstreamen sluttede uden svar"));
                    }
                });
        requests.onNext(message);
        requests.onCompleted();
        return result.get(6, TimeUnit.SECONDS);
    }

    // Hent fejlkoden, så testen ovenfor kan vise When og Then hver for sig.
    private static Status.Code roomError(Channel channel, String name) {
        var error = assertThrows(StatusRuntimeException.class, () -> createRoom(channel, name));
        return error.getStatus().getCode();
    }

    private static Status.Code messageError(Channel channel, ChatMessageRequest message) {
        ExecutionException error = assertThrows(ExecutionException.class, () -> sendMessage(channel, message));
        return Status.fromThrowable(error.getCause()).getCode();
    }
}

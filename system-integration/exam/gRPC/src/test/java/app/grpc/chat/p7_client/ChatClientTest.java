package app.grpc.chat.p7_client;

import app.grpc.generated.ChatMessageRequest;
import app.grpc.generated.ChatMessageResponse;
import app.grpc.generated.ChatServiceGrpc;
import app.grpc.generated.CreateRoomRequest;
import app.grpc.generated.RoomResponse;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChatClientTest {
    private TestChatService testService;
    private io.grpc.Server server;
    private ManagedChannel channel;
    private ChatClient chatClient;

    @BeforeEach
    void startTestServer() throws IOException {
        String serverName = InProcessServerBuilder.generateName();
        testService = new TestChatService();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(testService)
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(serverName)
                .directExecutor()
                .build();
        chatClient = new ChatClient(channel);
    }

    @AfterEach
    void stopTestServer() throws InterruptedException {
        channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        server.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
    }

    // Positive tests

    @Test
    @DisplayName("Positiv: Klienten opretter et chatrum")
    void createRoomSucceeds() {
        // Given: En gRPC-server, der accepterer oprettelse af chatrum.
        // When: Klienten opretter et rum.
        RoomResponse room = chatClient.createRoom("study-room");

        // Then: Klienten får rummets ID og navn tilbage.
        assertEquals(TestChatService.ROOM_ID, room.getRoomId());
        assertEquals("study-room", room.getRoomName());
        assertEquals("study-room", testService.receivedRoomName);
    }

    @Test
    @DisplayName("Positiv: Klienten sender og modtager en chatbesked")
    void chatMessageSucceeds() throws Exception {
        // Given: Klienten er klar til at sende og modtage chatbeskeder.
        CompletableFuture<ChatMessageResponse> reply = new CompletableFuture<>();
        StreamObserver<ChatMessageRequest> chat = chatClient.openChat(new StreamObserver<>() {
            @Override
            public void onNext(ChatMessageResponse response) {
                reply.complete(response);
            }

            @Override
            public void onError(Throwable error) {
                reply.completeExceptionally(error);
            }

            @Override
            public void onCompleted() {
            }
        });

        // When: Klienten sender en besked i chatrummet.
        chat.onNext(ChatMessageRequest.newBuilder()
                .setRoomId(TestChatService.ROOM_ID)
                .setSender("Ada")
                .setContent("Hej")
                .build());
        ChatMessageResponse response = reply.get(5, TimeUnit.SECONDS);

        // Then: Klienten modtager beskeden, og serveren har modtaget klientens data.
        assertEquals("Ada", response.getSender());
        assertEquals("Hej", response.getContent());
        assertEquals(TestChatService.ROOM_ID, testService.receivedMessage.getRoomId());
    }

    // Negative tests

    @Test
    @DisplayName("Negativ: Klienten får fejl, når chatrummet allerede findes")
    void createRoomAlreadyExists() {
        // Given: Serveren afviser oprettelsen, fordi rumnavnet allerede findes.
        testService.createRoomFailure = Status.ALREADY_EXISTS;

        // When: Klienten forsøger at oprette rummet igen.
        StatusRuntimeException error = assertThrows(
                StatusRuntimeException.class,
                () -> chatClient.createRoom("study-room"));

        // Then: Klienten modtager serverens ALREADY_EXISTS-status.
        assertEquals(Status.Code.ALREADY_EXISTS, error.getStatus().getCode());
    }

    @Test
    @DisplayName("Negativ: Klienten får fejl, når chatrummet ikke findes")
    void chatRoomNotFound() throws Exception {
        // Given: Serveren afviser beskeder til et chatrum, der ikke findes.
        testService.chatFailure = Status.NOT_FOUND;
        CompletableFuture<Throwable> streamError = new CompletableFuture<>();
        StreamObserver<ChatMessageRequest> chat = chatClient.openChat(new StreamObserver<>() {
            @Override
            public void onNext(ChatMessageResponse response) {
            }

            @Override
            public void onError(Throwable error) {
                streamError.complete(error);
            }

            @Override
            public void onCompleted() {
            }
        });

        // When: Klienten sender en besked til rummet.
        chat.onNext(ChatMessageRequest.newBuilder()
                .setRoomId(TestChatService.ROOM_ID)
                .setSender("Ada")
                .setContent("Hej")
                .build());
        Throwable error = streamError.get(5, TimeUnit.SECONDS);

        // Then: Klienten modtager serverens NOT_FOUND-status.
        StatusRuntimeException statusError =
                assertInstanceOf(StatusRuntimeException.class, error);
        assertEquals(Status.Code.NOT_FOUND, statusError.getStatus().getCode());
    }

    // Efterligner serveren, så klienten kan testes uden database.
    private static final class TestChatService extends ChatServiceGrpc.ChatServiceImplBase {
        private static final String ROOM_ID = "00000000-0000-0000-0000-000000000001";

        private String receivedRoomName;
        private ChatMessageRequest receivedMessage;
        private Status createRoomFailure;
        private Status chatFailure;

        @Override
        public void createRoom(
                CreateRoomRequest request,
                StreamObserver<RoomResponse> responseObserver) {
            if (createRoomFailure != null) {
                responseObserver.onError(createRoomFailure.asRuntimeException());
                return;
            }
            receivedRoomName = request.getRoomName();
            responseObserver.onNext(RoomResponse.newBuilder()
                    .setRoomId(ROOM_ID)
                    .setRoomName(receivedRoomName)
                    .setCreatedAt(1)
                    .build());
            responseObserver.onCompleted();
        }

        @Override
        public StreamObserver<ChatMessageRequest> chat(
                StreamObserver<ChatMessageResponse> responseObserver) {
            return new StreamObserver<>() {
                @Override
                public void onNext(ChatMessageRequest request) {
                    if (chatFailure != null) {
                        responseObserver.onError(chatFailure.asRuntimeException());
                        return;
                    }
                    receivedMessage = request;
                    responseObserver.onNext(ChatMessageResponse.newBuilder()
                            .setRoomId(request.getRoomId())
                            .setSender(request.getSender())
                            .setContent(request.getContent())
                            .setSentAt(1)
                            .build());
                }

                @Override
                public void onError(Throwable error) {
                }

                @Override
                public void onCompleted() {
                    responseObserver.onCompleted();
                }
            };
        }
    }
}

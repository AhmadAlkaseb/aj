package p6_client;

import app.grpc.generated.ChatMessageRequest;
import app.grpc.generated.ChatMessageResponse;
import app.grpc.generated.ChatServiceGrpc;
import app.grpc.generated.CreateRoomRequest;
import app.grpc.generated.RoomResponse;
import io.grpc.Channel;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import p5_security.csrf.CsrfSessionInterceptor;
import io.grpc.stub.StreamObserver;

// Samler klientens gRPC-kald. ChatServiceGrpc er genereret ud fra chat.proto.
public final class ChatClient {
    
    // En stub er klientens adgang til serverens RPC-metoder.
    // Blocking-stubben venter på svaret, før programmet fortsætter.
    private final ChatServiceGrpc.ChatServiceBlockingStub blockingStub;

    // Den asynkrone stub bruges til chat, hvor beskeder sendes og modtages løbende.
    private final ChatServiceGrpc.ChatServiceStub asyncStub;

    public ChatClient(Channel channel, SessionClient.Session session) {
        // Begge stubs bruger den samme forbindelse til serveren.
        // Den kode, som opretter forbindelsen, har også ansvaret for at lukke den.
        // Send den anonyme session og dens CSRF-token med begge typer gRPC-kald.
        Metadata headers = new Metadata();
        headers.put(CsrfSessionInterceptor.SESSION_ID, session.sessionId());
        headers.put(CsrfSessionInterceptor.CSRF_TOKEN, session.csrfToken());
        var metadata = MetadataUtils.newAttachHeadersInterceptor(headers);
        blockingStub = ChatServiceGrpc.newBlockingStub(channel).withInterceptors(metadata);
        asyncStub = ChatServiceGrpc.newStub(channel).withInterceptors(metadata);
    }

    public RoomResponse createRoom(String roomName) {
        // Byg en Protobuf-request med rumnavnet, og kald serverens CreateRoom-metode.
        // Metoden venter på ét RoomResponse. Fejl fra serveren kastes som gRPC-exceptions.
        return blockingStub.createRoom(CreateRoomRequest.newBuilder()
                .setRoomName(roomName)
                .build());
    }

    public StreamObserver<ChatMessageRequest> openChat(
            StreamObserver<ChatMessageResponse> responseObserver) {
        // Åbn en tovejsstream: responseObserver modtager beskeder fra serveren via onNext.
        // Dens onError og onCompleted håndterer henholdsvis fejl og afslutning fra serveren.
        // Den returnerede observer bruges til at sende beskeder med onNext og afslutte med onCompleted.
        // Dermed kan klienten sende og modtage flere beskeder uden et nyt RPC-kald for hver besked.
        return asyncStub.chat(responseObserver);
    }
}

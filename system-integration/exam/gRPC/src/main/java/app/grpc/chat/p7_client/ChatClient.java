package app.grpc.chat.p7_client;

import app.grpc.generated.ChatMessageRequest;
import app.grpc.generated.ChatMessageResponse;
import app.grpc.generated.ChatServiceGrpc;
import app.grpc.generated.CreateRoomRequest;
import app.grpc.generated.RoomResponse;
import io.grpc.ManagedChannel;
import io.grpc.stub.StreamObserver;

public final class ChatClient {
    private final ChatServiceGrpc.ChatServiceBlockingStub blockingStub;
    private final ChatServiceGrpc.ChatServiceStub asyncStub;

    public ChatClient(ManagedChannel channel) {
        blockingStub = ChatServiceGrpc.newBlockingStub(channel);
        asyncStub = ChatServiceGrpc.newStub(channel);
    }

    public RoomResponse createRoom(String roomName) {
        return blockingStub.createRoom(CreateRoomRequest.newBuilder()
                .setRoomName(roomName)
                .build());
    }

    public StreamObserver<ChatMessageRequest> openChat(
            StreamObserver<ChatMessageResponse> responseObserver) {
        return asyncStub.chat(responseObserver);
    }
}

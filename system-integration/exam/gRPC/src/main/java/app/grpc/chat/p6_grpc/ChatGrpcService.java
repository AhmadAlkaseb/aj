package app.grpc.chat.p6_grpc;

import app.grpc.chat.p3_models.ChatMessage;
import app.grpc.chat.p3_models.ChatRoom;
import app.grpc.chat.p5_business.ChatService;
import app.grpc.generated.ChatMessageRequest;
import app.grpc.generated.ChatMessageResponse;
import app.grpc.generated.ChatServiceGrpc;
import app.grpc.generated.CreateRoomRequest;
import app.grpc.generated.RoomResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

public final class ChatGrpcService extends ChatServiceGrpc.ChatServiceImplBase {
    private final ChatService chatService;

    // Holder styr på de aktive forbindelser, der modtager beskeder i hvert chatrum.
    private final ConcurrentHashMap<UUID, CopyOnWriteArraySet<StreamObserver<ChatMessageResponse>>>
            roomSubscribers = new ConcurrentHashMap<>();

    public ChatGrpcService(ChatService chatService) {
        this.chatService = chatService;
    }

    @Override
    public void createRoom(
            CreateRoomRequest request,
            StreamObserver<RoomResponse> responseObserver) {
        try {
            ChatRoom room = chatService.createRoom(request.getRoomName());
            responseObserver.onNext(RoomResponse.newBuilder()
                    .setRoomId(room.id().toString())
                    .setRoomName(room.name())
                    .setCreatedAt(Math.toIntExact(room.createdAt().getEpochSecond()))
                    .build());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException exception) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription(exception.getMessage())
                    .asRuntimeException());
        } catch (SQLException exception) {
            Status status = "23505".equals(exception.getSQLState())
                    ? Status.ALREADY_EXISTS.withDescription("A chat room with that name already exists")
                    : Status.INTERNAL.withDescription("Could not create chat room");
            responseObserver.onError(status.withCause(exception).asRuntimeException());
        }
    }

    @Override
    public StreamObserver<ChatMessageRequest> chat(
            StreamObserver<ChatMessageResponse> responseObserver) {
        return new StreamObserver<>() {
            private UUID subscribedRoomId;
            private boolean terminated;

            @Override
            public void onNext(ChatMessageRequest request) {
                if (terminated) {
                    return;
                }

                try {
                    UUID requestRoomId = UUID.fromString(request.getRoomId());
                    if (subscribedRoomId != null && !subscribedRoomId.equals(requestRoomId)) {
                        throw new IllegalArgumentException(
                                "A chat stream can only send messages to one room");
                    }

                    ChatMessage message = chatService.sendMessage(
                            request.getRoomId(), request.getSender(), request.getContent());
                    if (subscribedRoomId == null) {
                        subscribedRoomId = requestRoomId;
                        roomSubscribers.computeIfAbsent(
                                subscribedRoomId, ignored -> new CopyOnWriteArraySet<>())
                                .add(responseObserver);
                    }
                    broadcast(subscribedRoomId, toResponse(message));
                } catch (IllegalArgumentException exception) {
                    fail(Status.INVALID_ARGUMENT
                            .withDescription(exception.getMessage())
                            .asRuntimeException());
                } catch (java.util.NoSuchElementException exception) {
                    fail(Status.NOT_FOUND
                            .withDescription(exception.getMessage())
                            .asRuntimeException());
                } catch (SQLException exception) {
                    fail(Status.INTERNAL
                            .withDescription("Could not process chat message")
                            .withCause(exception)
                            .asRuntimeException());
                }
            }

            @Override
            public void onError(Throwable throwable) {
                terminate();
            }

            @Override
            public void onCompleted() {
                terminate();
                responseObserver.onCompleted();
            }

            private void fail(io.grpc.StatusRuntimeException error) {
                terminate();
                responseObserver.onError(error);
            }

            private void terminate() {
                terminated = true;
                unsubscribe();
            }

            private void unsubscribe() {
                if (subscribedRoomId != null) {
                    roomSubscribers.computeIfPresent(subscribedRoomId, (roomId, subscribers) -> {
                        subscribers.remove(responseObserver);
                        return subscribers.isEmpty() ? null : subscribers;
                    });
                }
            }
        };
    }

    private void broadcast(UUID roomId, ChatMessageResponse response) {
        CopyOnWriteArraySet<StreamObserver<ChatMessageResponse>> subscribers =
                roomSubscribers.get(roomId);
        if (subscribers != null) {
            subscribers.forEach(subscriber -> {
                synchronized (subscriber) {
                    subscriber.onNext(response);
                }
            });
        }
    }

    private ChatMessageResponse toResponse(ChatMessage message) {
        return ChatMessageResponse.newBuilder()
                .setRoomId(message.roomId().toString())
                .setSender(message.sender())
                .setContent(message.content())
                .setSentAt(Math.toIntExact(message.sentAt().getEpochSecond()))
                .build();
    }
}

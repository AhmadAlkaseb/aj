package p4_grpc;

import p1_persistence.model.ChatMessage;
import p1_persistence.model.ChatRoom;
import p3_controller.ChatController;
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

// Implementerer RPC-kaldene fra chat.proto. Basisklassen er genereret af Protobuf/gRPC.
// Controlleren håndterer validering og databasearbejde; denne klasse håndterer gRPC-svar og streams.
public final class ChatGrpcService extends ChatServiceGrpc.ChatServiceImplBase {
    private final ChatController chatService;

    // Holder styr på de aktive forbindelser, der modtager beskeder i hvert chatrum.
    private final ConcurrentHashMap<UUID, CopyOnWriteArraySet<StreamObserver<ChatMessageResponse>>>
            roomSubscribers = new ConcurrentHashMap<>();

    public ChatGrpcService(ChatController chatService) {
        this.chatService = chatService;
    }

    // Et almindeligt RPC-kald: klienten sender én request og modtager ét svar.
    @Override
    public void createRoom(
            CreateRoomRequest request,
            StreamObserver<RoomResponse> responseObserver) {
        try {
            // Opret rummet, og omdan Java-modellen til en Protobuf-besked.
            ChatRoom room = chatService.createRoom(request.getRoomName());
            responseObserver.onNext(RoomResponse.newBuilder()
                    .setRoomId(room.id().toString())
                    .setRoomName(room.name())
                    .setCreatedAt(Math.toIntExact(room.createdAt().getEpochSecond()))
                    .build());

            // onNext sender svaret; onCompleted fortæller klienten, at kaldet er afsluttet.
            responseObserver.onCompleted();

        } catch (IllegalArgumentException exception) {
            // Ugyldigt input sendes tilbage som en gRPC-status i stedet for en HTTP-status.
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription(exception.getMessage())
                    .asRuntimeException());

        } catch (SQLException exception) {
            // PostgreSQL-koden 23505 betyder brud på en unik værdi, fx et eksisterende rumnavn.
            // Andre databasefejl giver en generel fejlbesked til klienten.
            Status status = "23505".equals(exception.getSQLState())
                    ? Status.ALREADY_EXISTS.withDescription("A chat room with that name already exists")
                    : Status.INTERNAL.withDescription("Could not create chat room");
            responseObserver.onError(status.withCause(exception).asRuntimeException());
        }
    }

    // Tovejsstreaming: klient og server kan sende flere beskeder over samme RPC-kald.
    // responseObserver sender til klienten; den returnerede observer modtager fra klienten.
    @Override
    public StreamObserver<ChatMessageRequest> chat(
            StreamObserver<ChatMessageResponse> responseObserver) {
        return new StreamObserver<>() {
            // Streamen tilknyttes ét rum ved den første gyldige, gemte besked.
            private UUID subscribedRoomId;

            // Ignorér nye beskeder, når streamen er afsluttet.
            private boolean terminated;

            // Kaldes hver gang klienten sender en besked.
            @Override
            public void onNext(ChatMessageRequest request) {
                if (terminated) {
                    return;
                }

                try {
                    // Kontrollér rummets id, og afvis forsøg på at skifte rum på samme stream.
                    UUID requestRoomId = UUID.fromString(request.getRoomId());
                    if (subscribedRoomId != null && !subscribedRoomId.equals(requestRoomId)) {
                        throw new IllegalArgumentException(
                                "A chat stream can only send messages to one room");
                    }

                    // Controlleren validerer beskeden, kontrollerer rummet og gemmer i databasen.
                    ChatMessage message = chatService.sendMessage(
                            request.getRoomId(), request.getSender(), request.getContent());

                    // Registrér klientens svarstream, så den kan modtage rummets beskeder.
                    if (subscribedRoomId == null) {
                        subscribedRoomId = requestRoomId;
                        roomSubscribers.computeIfAbsent(
                                subscribedRoomId, ignored -> new CopyOnWriteArraySet<>())
                                .add(responseObserver);
                    }

                    // Send den gemte besked til alle tilmeldte i rummet, inklusive afsenderen.
                    broadcast(subscribedRoomId, toResponse(message));

                } catch (IllegalArgumentException exception) {
                    fail(Status.INVALID_ARGUMENT
                            .withDescription(exception.getMessage())
                            .asRuntimeException());

                } catch (java.util.NoSuchElementException exception) {
                    // Rummet findes ikke.
                    fail(Status.NOT_FOUND
                            .withDescription(exception.getMessage())
                            .asRuntimeException());

                } catch (SQLException exception) {
                    // Skjul databasens interne fejlbesked for klienten.
                    fail(Status.INTERNAL
                            .withDescription("Could not process chat message")
                            .withCause(exception)
                            .asRuntimeException());
                }
            }

            @Override
            public void onError(Throwable throwable) {
                // Klientens stream fejlede: fjern dens tilmelding til rummet.
                terminate();
            }

            @Override
            public void onCompleted() {
                // Klienten er færdig med at sende; fjern tilmeldingen og afslut svarstreamen.
                terminate();
                responseObserver.onCompleted();
            }

            private void fail(io.grpc.StatusRuntimeException error) {
                // Ryd op, før serveren afslutter kaldet med en fejlstatus.
                terminate();
                responseObserver.onError(error);
            }

            private void terminate() {
                terminated = true;
                unsubscribe();
            }

            private void unsubscribe() {
                // Fjern klienten fra rummet. Et tomt sæt fjernes også fra oversigten.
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
        // Find de aktive svarstreams for dette rum.
        CopyOnWriteArraySet<StreamObserver<ChatMessageResponse>> subscribers =
                roomSubscribers.get(roomId);
        if (subscribers != null) {
            subscribers.forEach(subscriber -> {
                
                // Flere klienter kan sende samtidig. Skriv kun én besked ad gangen til hver modtager.
                synchronized (subscriber) {
                    subscriber.onNext(response);
                }
            });
        }
    }

    private ChatMessageResponse toResponse(ChatMessage message) {
        // Oversæt databasemodellen til Protobuf-formatet, som klienten modtager.
        // Tidspunktet sendes som antal sekunder siden 1. januar 1970 (UTC).
        return ChatMessageResponse.newBuilder()
                .setRoomId(message.roomId().toString())
                .setSender(message.sender())
                .setContent(message.content())
                .setSentAt(Math.toIntExact(message.sentAt().getEpochSecond()))
                .build();
    }
}

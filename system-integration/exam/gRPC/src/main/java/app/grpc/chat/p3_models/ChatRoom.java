package app.grpc.chat.p3_models;

import java.time.Instant;
import java.util.UUID;

public record ChatRoom(UUID id, String name, Instant createdAt) {
}

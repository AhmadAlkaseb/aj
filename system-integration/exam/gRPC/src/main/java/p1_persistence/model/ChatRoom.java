package p1_persistence.model;

import java.time.Instant;
import java.util.UUID;

public record ChatRoom(UUID id, String name, Instant createdAt) {
}

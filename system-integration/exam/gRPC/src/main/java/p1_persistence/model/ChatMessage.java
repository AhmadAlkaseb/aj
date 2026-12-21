package p1_persistence.model;

import java.time.Instant;
import java.util.UUID;

public record ChatMessage(
        long id,
        UUID roomId,
        String sender,
        String content,
        Instant sentAt) {
}

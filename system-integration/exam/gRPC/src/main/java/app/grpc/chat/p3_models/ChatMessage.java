package app.grpc.chat.p3_models;

import java.time.Instant;
import java.util.UUID;

public record ChatMessage(
        long id,
        UUID roomId,
        String sender,
        String content,
        Instant sentAt) {
}

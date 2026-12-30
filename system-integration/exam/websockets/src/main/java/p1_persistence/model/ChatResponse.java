package p1_persistence.model;

// Repræsenterer en JSON-besked fra serveren til WebSocket-klienten.
public record ChatResponse(
        String type,
        String requestId,
        Object payload) {
}

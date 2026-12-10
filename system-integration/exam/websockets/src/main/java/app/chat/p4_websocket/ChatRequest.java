package app.chat.p4_websocket;

import com.fasterxml.jackson.databind.JsonNode;

// Repræsenterer en JSON-besked fra WebSocket-klienten.
// En record opretter automatisk en konstruktør og adgangsmetoder til felterne.
public record ChatRequest(
        // Operationen: authenticate, createRoom, joinRoom eller chat.
        String type,
        // Klientens valgfrie ID, som sendes tilbage i svaret.
        String requestId,
        // Operationens data. Felterne varierer efter beskedtypen.
        JsonNode payload) {
}

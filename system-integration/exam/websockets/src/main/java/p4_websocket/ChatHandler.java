package p4_websocket;

import p1_persistence.model.ChatRequest;
import p1_persistence.model.ChatResponse;
import p3_controller.ChatController;
import p3_controller.RoomNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledFuture;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class ChatHandler extends TextWebSocketHandler {
    private static final int MAX_MESSAGE_SIZE = 16384;
    private static final int MAX_REQUEST_ID_LENGTH = 100;
    private static final int AUTHENTICATION_TIMEOUT_SECONDS = 10;

    private final ObjectMapper json;
    private final ChatController chatController;
    private final ConcurrentMap<String, Connection> connections = new ConcurrentHashMap<>();
    private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

    // Tilstand for én klient. volatile gør ændringer synlige på tværs af tråde.
    private static class Connection {
        final WebSocketSession socket;
        volatile boolean authenticated;
        volatile UUID room;
        // Gør det muligt at annullere timeouten, når klientens CSRF-token er godkendt.
        ScheduledFuture<?> timeout;

        Connection(WebSocketSession socket) {
            this.socket = socket;
        }
    }

    public ChatHandler(ObjectMapper json, ChatController chatController) {
        // Bruges til at læse JSON fra klienten og omdanne svar til JSON.
        this.json = json;

        // Bruges til at oprette rum, kontrollere rum-ID'er og gemme chatbeskeder.
        this.chatController = chatController;

        // Bruger én tråd til at håndtere klienternes CSRF-timeouts.
        scheduler.setPoolSize(1);

        // Giver schedulerens tråd et genkendeligt navn.
        scheduler.setThreadNamePrefix("ws-auth-");

        // Starter scheduleren, så den kan modtage planlagte opgaver.
        scheduler.initialize();
    }

    // WebSocket-hændelser

    // Spring kalder metoden, når en ny WebSocket-forbindelse er åbnet.
    @Override
    public void afterConnectionEstablished(WebSocketSession socket) {
        socket.setTextMessageSizeLimit(MAX_MESSAGE_SIZE);
        // Sætter grænsen for binære beskeder til 0 bytes, da chatten bruger tekst.
        socket.setBinaryMessageSizeLimit(0);

        // Opretter et objekt, der holder styr på klientens forbindelse og tilstand.
        Connection connection = new Connection(socket);

        // Gemmer forbindelsen med socketens ID, så den kan findes ved nye beskeder.
        connections.put(socket.getId(), connection);

        // Klienten skal sende sit CSRF-token inden for 10 sekunder.
        connection.timeout = scheduler.schedule(() -> {
            if (!connection.authenticated) {
                removeConnection(socket);
                closeConnection(socket, CloseStatus.POLICY_VIOLATION);
            }
        }, Instant.now().plusSeconds(AUTHENTICATION_TIMEOUT_SECONDS));
    }

    // Modtager JSON, kontrollerer beskeden og oversætter kendte fejl til svar.
    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) throws IOException {

        Connection connection = connections.get(socket.getId());

        if (connection == null) {
            return;
        }

        String requestId = "";
        try {
            ChatRequest request = readRequest(message);
            requestId = readRequestId(request);

            if (!connection.authenticated) {
                authenticate(connection, request, requestId);
                return;
            }

            handleRequest(connection, request, requestId);

        } catch (JsonProcessingException exception) {
            sendError(connection, requestId, "INVALID_ARGUMENT", "Invalid JSON or message structure");

        } catch (IllegalArgumentException exception) {
            sendError(connection, requestId, "INVALID_ARGUMENT", exception.getMessage());

        } catch (RoomNotFoundException exception) {
            sendError(connection, requestId, "NOT_FOUND", "Room does not exist");

        } catch (DuplicateKeyException exception) {
            sendError(connection, requestId, "ALREADY_EXISTS", "Room name already exists");

        } catch (DataAccessException exception) {
            sendError(connection, requestId, "INTERNAL", "Database operation failed");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        removeConnection(socket);
    }

    @Override
    public void handleTransportError(WebSocketSession socket, Throwable error) {
        removeConnection(socket);
        closeConnection(socket, CloseStatus.SERVER_ERROR);
    }

    // Godkendelse og operationer

    // Kontrollerer CSRF-tokenet. Dette er ikke et brugerlogin.
    private void authenticate(Connection connection, ChatRequest request, String requestId) throws IOException {
        String suppliedToken = readTextField(request.payload(), "token");
        String expectedToken = (String) connection.socket.getAttributes().get("csrf");

        boolean validToken = expectedToken != null && MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                suppliedToken.getBytes(StandardCharsets.UTF_8));

        if (!"authenticate".equals(request.type()) || !validToken) {
            sendError(connection, requestId, "FORBIDDEN", "A valid CSRF token is required");
            closeConnection(connection.socket, CloseStatus.POLICY_VIOLATION);
            return;
        }

        connection.authenticated = true;
        connection.timeout.cancel(false);
        connection.socket.getAttributes().remove("csrf");
        send(connection, "authenticated", requestId, Map.of());
    }

    private void handleRequest(Connection connection, ChatRequest request, String requestId) throws IOException {
        switch (request.type()) {
            case "createRoom" -> createRoom(connection, request.payload(), requestId);
            case "joinRoom" -> joinRoom(connection, request.payload(), requestId);
            case "chat" -> chat(connection, request.payload(), requestId);
            default -> throw new IllegalArgumentException("Unknown message type");
        }
    }

    private void createRoom(Connection connection, JsonNode payload, String requestId) throws IOException {
        String name = readTextField(payload, "room_name");
        Map<String, Object> room = chatController.createRoom(name);
        send(connection, "roomCreated", requestId, room);
    }

    private void joinRoom(Connection connection, JsonNode payload, String requestId) throws IOException {
        connection.room = chatController.requireExistingRoom(readTextField(payload, "room_id"));
        send(connection, "roomJoined", requestId, Map.of("room_id", connection.room));
    }

    private void chat(Connection connection, JsonNode payload, String requestId) {
        UUID room = chatController.requireExistingRoom(readTextField(payload, "room_id"));
        String sender = readTextField(payload, "sender");
        String content = readTextField(payload, "content");

        // Gem beskeden før den sendes til klienterne i rummet.
        Map<String, Object> savedMessage = chatController.chat(room, sender, content);
        connection.room = room;
        broadcast(connection, requestId, savedMessage);
    }

    // Hjælpemetoder til at læse og validere beskeder

    private ChatRequest readRequest(TextMessage message) throws JsonProcessingException {
        ChatRequest request = json.readValue(message.getPayload(), ChatRequest.class);

        if (request == null || request.type() == null
                || request.payload() == null || !request.payload().isObject()) {
            throw new IllegalArgumentException("type and object payload are required");
        }

        return request;
    }

    // requestId bruges til at koble et svar til klientens forespørgsel.
    private String readRequestId(ChatRequest request) {
        String requestId = request.requestId() == null ? "" : request.requestId();

        if (requestId.length() > MAX_REQUEST_ID_LENGTH) {
            throw new IllegalArgumentException("requestId is too long");
        }

        return requestId;
    }

    private String readTextField(JsonNode payload, String name) {
        JsonNode value = payload.get(name);

        if (value == null || !value.isTextual()) {
            throw new IllegalArgumentException(name + " must be a string");
        }

        return value.textValue();
    }

    // Hjælpemetoder til at sende beskeder

    private void broadcast(Connection sender, String requestId, Map<String, Object> message) {
        for (Connection recipient : connections.values()) {
            if (!recipient.authenticated || !sender.room.equals(recipient.room)) {
                continue;
            }

            try {
                // Kun afsenderen får requestId med, så svaret kan kobles til den oprindelige forespørgsel.
                String recipientRequestId = recipient == sender ? requestId : "";
                send(recipient, "chatMessage", recipientRequestId, message);
                
            } catch (IOException | RuntimeException exception) {
                // En defekt forbindelse må ikke stoppe beskeden til de øvrige klienter.
                removeConnection(recipient.socket);
                closeConnection(recipient.socket, CloseStatus.SERVER_ERROR);
            }
        }
    }

    private void sendError(Connection connection, String requestId, String code, String message) throws IOException {
        send(connection, "error", requestId, Map.of("code", code, "message", message));
    }

    private void send(Connection connection, String type, String requestId, Object payload) throws IOException {
        // Flere klienttråde kan sende til samme modtager. Send én besked ad gangen.
        synchronized (connection.socket) {
            if (connection.socket.isOpen()) {
                String response = json.writeValueAsString(
                        new ChatResponse(type, requestId, payload));
                connection.socket.sendMessage(new TextMessage(response));
            }
        }
    }

    // Oprydning og nedlukning

    private void removeConnection(WebSocketSession socket) {
        Connection connection = connections.remove(socket.getId());
        
        // Annullerer kun timeouten, hvis både forbindelsen og timeout-opgaven findes.
        if (connection != null && connection.timeout != null) {
            connection.timeout.cancel(false);
        }
    }

    private void closeConnection(WebSocketSession socket, CloseStatus status) {
        try {
            socket.close(status);
        } catch (IOException ignored) {
            // Oprydningen fortsætter, selv hvis forbindelsen ikke kan lukkes.
        }
    }

    // Spring kalder metoden, når serveren lukkes.
    @PreDestroy
    public void shutdown() {
        scheduler.shutdown();
        connections.values().forEach(connection -> closeConnection(connection.socket, CloseStatus.GOING_AWAY));
        connections.clear();
    }
}

package app.chat.p2_business;

import app.chat.p1_database.ChatRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ChatService {
    private static final int MAX_ROOM_NAME_LENGTH = 100;
    private static final int MAX_SENDER_LENGTH = 80;
    private static final int MAX_CONTENT_LENGTH = 2000;

    private final ChatRepository repository;

    public ChatService(ChatRepository repository) {
        this.repository = repository;
    }

    public Map<String, Object> createRoom(String name) {
        String validatedName = validateText(name, MAX_ROOM_NAME_LENGTH, "room_name");

        return repository.createRoom(validatedName);
    }

    public UUID requireExistingRoom(String roomId) {
        if (roomId == null) {
            throw new IllegalArgumentException("room_id is required");
        }

        UUID id;
        try {
            id = UUID.fromString(roomId);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("room_id must be a UUID");
        }

        if (!repository.roomExists(id)) {
            throw new RoomNotFoundException();
        }

        return id;
    }

    public Map<String, Object> chat(UUID room, String sender, String content) {
        String validatedSender = validateText(sender, MAX_SENDER_LENGTH, "sender");
        String validatedContent = validateText(content, MAX_CONTENT_LENGTH, "content");

        return repository.save(room, validatedSender, validatedContent);
    }

    // Chat accepts plain text only. Clients must also render messages as text.
    private String validateText(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }

        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters");
        }

        if (value.contains("<") || value.contains(">")) {
            throw new IllegalArgumentException(field + " must not contain < or >");
        }

        if (containsUnsupportedControlCharacters(value)) {
            throw new IllegalArgumentException(field + " contains unsupported control characters");
        }

        return value.strip();
    }

    // Finder kontroltegn, som ikke er tilladt. Linjeskift og tabulator er tilladt.
    private boolean containsUnsupportedControlCharacters(String value) {
        return value.codePoints().anyMatch(character ->
                Character.isISOControl(character) && character != '\n' && character != '\t');
    }
}

package p3_controller;

import p1_persistence.model.ChatMessage;
import p1_persistence.model.ChatRoom;
import p2_dao.ChatRoomRepository;
import p2_dao.MessageRepository;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.UUID;

public final class ChatController {
    private final ChatRoomRepository chatRoomRepository;
    private final MessageRepository messageRepository;

    public ChatController(
            ChatRoomRepository chatRoomRepository,
            MessageRepository messageRepository) {
        this.chatRoomRepository = chatRoomRepository;
        this.messageRepository = messageRepository;
    }

    public ChatRoom createRoom(String roomName) throws SQLException {
        return chatRoomRepository.create(MessageValidator.validateRoomName(roomName));
    }

    public ChatMessage sendMessage(String roomId, String sender, String content)
            throws SQLException {
        UUID parsedRoomId;
        try {
            parsedRoomId = UUID.fromString(roomId);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("room_id must be a valid UUID", exception);
        }

        if (chatRoomRepository.findById(parsedRoomId).isEmpty()) {
            throw new NoSuchElementException("Chat room was not found");
        }

        ChatMessage message = new ChatMessage(
                0,
                parsedRoomId,
                MessageValidator.validateSender(sender),
                MessageValidator.validateContent(content),
                null);
        return messageRepository.create(message);
    }
}

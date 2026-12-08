package app.grpc.chat.p5_business;

import app.grpc.chat.p3_models.ChatMessage;
import app.grpc.chat.p3_models.ChatRoom;
import app.grpc.chat.p4_repositories.ChatRoomRepository;
import app.grpc.chat.p4_repositories.MessageRepository;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.UUID;

public final class ChatService {
    private final ChatRoomRepository chatRoomRepository;
    private final MessageRepository messageRepository;

    public ChatService(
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

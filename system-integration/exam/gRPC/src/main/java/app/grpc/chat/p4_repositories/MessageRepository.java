package app.grpc.chat.p4_repositories;

import app.grpc.chat.p2_database.DatabaseConfig;
import app.grpc.chat.p3_models.ChatMessage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class MessageRepository {
    private final DatabaseConfig databaseConfig;

    public MessageRepository(DatabaseConfig databaseConfig) {
        this.databaseConfig = databaseConfig;
    }

    public ChatMessage create(ChatMessage message) throws SQLException {
        String sql = """
                INSERT INTO chat_messages (room_id, sender, content)
                VALUES (?, ?, ?)
                RETURNING id, room_id, sender, content, sent_at
                """;

        try (Connection connection = databaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, message.roomId());
            statement.setString(2, message.sender());
            statement.setString(3, message.content());
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return new ChatMessage(
                        result.getLong("id"),
                        result.getObject("room_id", java.util.UUID.class),
                        result.getString("sender"),
                        result.getString("content"),
                        result.getTimestamp("sent_at").toInstant());
            }
        }
    }
}

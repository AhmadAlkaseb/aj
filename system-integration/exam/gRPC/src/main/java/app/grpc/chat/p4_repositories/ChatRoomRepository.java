package app.grpc.chat.p4_repositories;

import app.grpc.chat.p2_database.DatabaseConfig;
import app.grpc.chat.p3_models.ChatRoom;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public final class ChatRoomRepository {
    private final DatabaseConfig databaseConfig;

    public ChatRoomRepository(DatabaseConfig databaseConfig) {
        this.databaseConfig = databaseConfig;
    }

    public ChatRoom create(String name) throws SQLException {
        String sql = """
                INSERT INTO chat_rooms (name)
                VALUES (?)
                RETURNING id, name, created_at
                """;

        try (Connection connection = databaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return new ChatRoom(
                        result.getObject("id", UUID.class),
                        result.getString("name"),
                        result.getTimestamp("created_at").toInstant());
            }
        }
    }

    public Optional<ChatRoom> findById(UUID id) throws SQLException {
        String sql = """
                SELECT id, name, created_at
                FROM chat_rooms
                WHERE id = ?
                """;

        try (Connection connection = databaseConfig.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new ChatRoom(
                        result.getObject("id", UUID.class),
                        result.getString("name"),
                        result.getTimestamp("created_at").toInstant()));
            }
        }
    }
}

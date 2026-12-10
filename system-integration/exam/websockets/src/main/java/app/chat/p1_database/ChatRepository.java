package app.chat.p1_database;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRepository {
    private final JdbcTemplate db;

    public ChatRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Map<String, Object> createRoom(String name) {
        String sql = """
                INSERT INTO chat_rooms (name)
                VALUES (?)
                RETURNING id AS room_id, name AS room_name,
                          EXTRACT(EPOCH FROM created_at)::bigint AS created_at
                """;

        return db.queryForMap(sql, name);
    }

    public boolean roomExists(UUID id) {
        String sql = "SELECT EXISTS(SELECT 1 FROM chat_rooms WHERE id = ?)";

        return Boolean.TRUE.equals(db.queryForObject(sql, Boolean.class, id));
    }

    public Map<String, Object> save(UUID room, String sender, String content) {
        String sql = """
                INSERT INTO chat_messages (room_id, sender, content)
                VALUES (?, ?, ?)
                RETURNING room_id, sender, content,
                          EXTRACT(EPOCH FROM sent_at)::bigint AS sent_at
                """;

        return db.queryForMap(sql, room, sender, content);
    }
}

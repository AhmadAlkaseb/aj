package app.sse.p2_repositories;

import app.sse.p1_models.ChatRoom;


import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRoomRepository {
    private final JdbcTemplate jdbc;

    public ChatRoomRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ChatRoom> findAll() {
        // Fixed SQL: no browser input is inserted into the query.
        return jdbc.query("SELECT id, name, created_at FROM chat_rooms ORDER BY created_at, id",
                (row, index) -> new ChatRoom(row.getObject("id", UUID.class),
                        row.getString("name"), row.getTimestamp("created_at").toInstant()));
    }
}

package app.grpc.chat.p2_database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConfig {
    private final String url;
    private final String username;
    private final String password;

    public DatabaseConfig() {
        this.url = System.getenv().getOrDefault(
                "DB_URL", "jdbc:postgresql://localhost:5432/grpc_chat");
        this.username = System.getenv().getOrDefault("DB_USER", "chat_user");
        this.password = System.getenv().getOrDefault("DB_PASSWORD", "local_dev_password");
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }
}

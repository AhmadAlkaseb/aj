package app.chat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ChatApplication {

    public static void main(String[] args) {
        int port = 443;

        // Port 443 er standard for HTTPS og behøver derfor ikke stå i adressen.
        String origin = port == 443 ? "https://localhost" : "https://localhost:" + port;
        System.setProperty("server.port", String.valueOf(port));
        System.setProperty("chat.allowed-origins", origin);

        SpringApplication.run(ChatApplication.class, args);
    }
}

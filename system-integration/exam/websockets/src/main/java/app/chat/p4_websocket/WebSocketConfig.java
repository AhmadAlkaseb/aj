package app.chat.p4_websocket;

import app.chat.p3_security.CsrfHandshakeInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket // Aktiverer Springs understøttelse af WebSocket.
public class WebSocketConfig implements WebSocketConfigurer {
    private final ChatHandler chatHandler;
    private final String[] allowedOrigins;

    public WebSocketConfig(
            ChatHandler chatHandler,
            @Value("${chat.allowed-origins}") String[] allowedOrigins) {
        this.chatHandler = chatHandler;
        // Hentes fra chat.allowed-origins i application.yml.
        this.allowedOrigins = allowedOrigins;
    }

    // Spring kalder metoden for at registrere serverens WebSocket-adresser.
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry
                // Forbindelser til /ws/chat håndteres af ChatHandler.
                .addHandler(chatHandler, "/ws/chat")
                // Afviser browserforespørgsler fra andre origins end de tilladte.
                // En origin består af protokol, værtsnavn og eventuel port.
                .setAllowedOrigins(allowedOrigins)
                // Kontrollerer sessionen og overfører CSRF-tokenet før åbningen.
                .addInterceptors(new CsrfHandshakeInterceptor());
    }
}

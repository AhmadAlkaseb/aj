package app.chat.p3_security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

// Kontrollerer HTTP-sessionen og overfører CSRF-tokenet til WebSocket-forbindelsen.
public class CsrfHandshakeInterceptor implements HandshakeInterceptor {

    // Et handshake er den indledende HTTP-forespørgsel, der åbner en WebSocket.
    // Spring kalder beforeHandshake før åbningen, så vi kan kontrollere forespørgslen.
    // true tillader åbningen, mens false afviser den.
    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler handler,
            Map<String, Object> attributes) {

        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            return false;
        }

        HttpServletRequest httpRequest = servletRequest.getServletRequest();

        // Klienten skal have en eksisterende session fra kaldet til /csrf.
        // false betyder, at vi ikke opretter en ny session her.
        if (httpRequest.getSession(false) == null) {
            return false;
        }

        CsrfToken csrfToken = (CsrfToken) httpRequest.getAttribute(CsrfToken.class.getName());
        if (csrfToken == null) {
            return false;
        }

        // ChatHandler sammenligner tokenet med klientens første WebSocket-besked.
        attributes.put("csrf", csrfToken.getToken());
        return true;
    }

    // Spring kalder afterHandshake efter forsøget på at åbne forbindelsen.
    // Den kan bruges til fx logning eller oprydning, også hvis handshaket fejlede.
    // Den kaldes ikke, når den efterfølgende chatsamtale slutter.
    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler handler,
            Exception exception) {}
}

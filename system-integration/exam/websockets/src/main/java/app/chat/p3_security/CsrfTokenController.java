package app.chat.p3_security;

import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CsrfTokenController {

    // Klienten kalder GET /csrf før WebSocket-forbindelsen åbnes.
    // Spring leverer et CSRF-token, som er knyttet til klientens HTTP-session.
    @GetMapping("/csrf")
    public Map<String, String> getCsrfToken(CsrfToken csrfToken, HttpServletResponse response) {
        // Tokenet må ikke gemmes i browserens eller en proxys cache.
        response.setHeader("Cache-Control", "no-store");

        // Returneres som JSON: { "token": "..." }.
        // Klienten beholder sessionscookien og sender tokenet i første WebSocket-besked.
        return Map.of("token", csrfToken.getToken());
    }
}

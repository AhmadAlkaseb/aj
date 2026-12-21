package p5_security.csrf;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
public class CsrfController {
    private final CsrfSessionRegistry sessions;

    public CsrfController(CsrfSessionRegistry sessions) { this.sessions = sessions; }

    // Opret en anonym HTTP-session og bind dens CSRF-token til gRPC-kontrollen.
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token, HttpServletRequest request) {
        String value = token.getToken(); // Udløs oprettelsen af tokenet og sessionen.
        var session = request.getSession();
        sessions.register(session, value);
        return Map.of("headerName", token.getHeaderName(), "token", value, "sessionId", session.getId());
    }

    // Dette HTTP-kald kræver CSRF-token og cookie. Derefter afvises sessionen også i gRPC.
    @DeleteMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}

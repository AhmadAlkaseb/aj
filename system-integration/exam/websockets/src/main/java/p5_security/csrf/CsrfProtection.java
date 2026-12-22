package p5_security.csrf;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

public final class CsrfProtection {
    private CsrfProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // Behold CSRF-kontrollen og gør sessionens token tilgængeligt som request-attribut.
        // CsrfHandshakeInterceptor overfører tokenet til WebSocket-forbindelsen.
        // ChatHandler kontrollerer klientens token i første besked.
        http.csrf(csrf -> csrf.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()));
    }
}

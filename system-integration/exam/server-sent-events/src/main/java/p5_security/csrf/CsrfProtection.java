package p5_security.csrf;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class CsrfProtection {
    private CsrfProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // POST opretter et abonnement og kræver et CSRF-token fra den samme HTTP-session.
        // SSE-strømmen er et læsende GET-kald; dér kontrollerer controlleren abonnementet.
        http.csrf(Customizer.withDefaults());
    }
}

package p5_security.csrf;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;

public final class CsrfProtection {
    private CsrfProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // Alle POST-kald kræver et CSRF-token, der passer til klientens session.
        // Det gælder også GraphQL-queries og login, da de sendes med POST.
        // Bearer-tokenet autentificeres ved hvert kald, uden at vi opretter et sessionslogin.
        // Behold derfor CSRF-tokenet i sessionen i stedet for at nulstille det ved hvert login-tjek.
        // Selve CSRF-kontrollen er stadig aktiv på alle ændrende HTTP-metoder.
        http.csrf(csrf -> csrf.sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()));
    }
}

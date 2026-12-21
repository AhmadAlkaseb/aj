package p5_security.csrf;

import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class CsrfProtection {
    private CsrfProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // Sessionen udleveres som JSON, ikke i en HTML-skabelon.
        // Brug tokenets værdi direkte, så samme token kan kontrolleres i gRPC-metadata.
        // Ændrende HTTP-kald kræver fortsat tokenet og den tilhørende sessionscookie.
        http.csrf(csrf -> csrf.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()));
    }

}

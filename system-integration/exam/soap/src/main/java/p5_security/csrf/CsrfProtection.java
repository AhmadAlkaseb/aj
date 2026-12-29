package p5_security.csrf;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class CsrfProtection {
    private CsrfProtection() { }
    public static void configure(HttpSecurity http) throws Exception {

        // Cross-Site Request Forgery
        
        http.csrf(Customizer.withDefaults())
                // Angiver, hvad der skal ske, når Spring afviser adgang.
                // errors er navnet på den konfiguration, vi tilpasser i denne lambda.
                .exceptionHandling(errors -> errors.accessDeniedHandler(
                        // Handleren modtager kaldet, svaret og den fejl, der udløste afvisningen.
                        // Et manglende eller ugyldigt CSRF-token afvises med HTTP 403 (Forbidden).
                        (request, response, exception) -> response.setStatus(403)));
    }
}

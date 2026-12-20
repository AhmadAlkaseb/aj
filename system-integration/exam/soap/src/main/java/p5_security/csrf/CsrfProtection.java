package p5_security.csrf;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class CsrfProtection {
    private CsrfProtection() { }
    public static void configure(HttpSecurity http) throws Exception {
        // Slår CSRF-beskyttelse til med Spring Securitys standardindstillinger.
        // CSRF er et forsøg på at få brugerens browser til at sende et uønsket kald fra et andet site.
        // Ved ændrende kald som POST, PUT og DELETE kontrollerer Spring et CSRF-token,
        // som klienten skal sende med, og som skal passe til brugerens session.
        // SOAP-kald bruger POST og kræver derfor også et gyldigt token. GET kræver normalt ikke et.
        
        http.csrf(Customizer.withDefaults())
                // Angiver, hvad der skal ske, når Spring afviser adgang.
                // errors er navnet på den konfiguration, vi tilpasser i denne lambda.
                .exceptionHandling(errors -> errors.accessDeniedHandler(
                        // Handleren modtager kaldet, svaret og den fejl, der udløste afvisningen.
                        // Et manglende eller ugyldigt CSRF-token afvises med HTTP 403 (Forbidden).
                        // Vi sætter kun statuskoden og skriver ingen fejltekst i svaret.
                        // Kaldet stoppes af Spring Security, før det når SOAP-servicen.
                        (request, response, exception) -> response.setStatus(403)));
    }
}

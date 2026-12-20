package p5_security.xss;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class XssProtection {
    private XssProtection() { }
    public static void configure(HttpSecurity http) throws Exception {
        // XSS opstår, hvis en browser udfører angriberens kode som en del af et sites indhold.
        // Her tilføjer Spring en Content-Security-Policy-header (CSP) til HTTP-svarene.
        // Headeren fortæller browseren, hvilke ressourcer den må indlæse for svaret.
        // headers er navnet på den headerkonfiguration, vi tilpasser i denne lambda.

        http.headers(headers -> headers.contentSecurityPolicy(csp ->
                // csp er konfigurationen af selve Content Security Policy.
                // default-src 'none' blokerer som udgangspunkt ressourcer som scripts,
                // billeder og stylesheets. Det begrænser muligheden for at udføre indsat kode.
                // frame-ancestors 'none' forhindrer sider i at indlejre svaret i fx en iframe.
                // Browseren håndhæver reglerne; de validerer eller renser ikke produktdata.
                // Produktnavne kontrolleres separat i ProductSoapService.
                csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
    }
}

package p5_security.xss;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class XssProtection {
    private XssProtection() { }
    public static void configure(HttpSecurity http) throws Exception {

        // Cross Site Scripting

        http.headers(headers -> headers.contentSecurityPolicy(csp ->
                // csp er konfigurationen af selve Content Security Policy.
                // default-src 'none' blokerer som udgangspunkt ressourcer som scripts,
                // billeder og stylesheets. Det begrænser muligheden for at udføre indsat kode.
                // frame-ancestors 'none' forhindrer sider i at indlejre svaret i fx en iframe.
                csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
    }
}

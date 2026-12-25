package p5_security.xss;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class XssProtection {
    private XssProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // API'et leverer JSON og SSE, som ikke har brug for scripts eller andre browserressourcer.
        // Dette er ekstra browserbeskyttelse; terminalklienten fortolker ikke data som HTML.
        http.headers(headers -> headers.contentSecurityPolicy(csp ->
                csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
        // Spring Security tilføjer desuden X-Content-Type-Options: nosniff som standard.
    }
}

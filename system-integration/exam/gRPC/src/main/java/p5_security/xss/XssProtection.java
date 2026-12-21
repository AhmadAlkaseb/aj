package p5_security.xss;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class XssProtection {
    private XssProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // HTTP-API'et returnerer JSON og behøver ingen scripts eller andre browserressourcer.
        http.headers(headers -> headers.contentSecurityPolicy(csp ->
                csp.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
        // Spring Security tilføjer som standard X-Content-Type-Options: nosniff.
    }

    public static void requirePlainText(String value) {
        // Beskeder, afsendernavne og rumnavne må kun indeholde almindelig tekst.
        // Afvis markup frem for at ændre beskedens indhold.
        // En fremtidig HTML-klient skal stadig vise data som tekst eller bruge korrekt escaping.
        if (value.contains("<") || value.contains(">")) {
            throw new IllegalArgumentException("Text must not contain HTML markup");
        }
    }

}

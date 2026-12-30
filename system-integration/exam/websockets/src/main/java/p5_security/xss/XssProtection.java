package p5_security.xss;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

public final class XssProtection {
    private XssProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // HTTP-svar må ikke indlæse ressourcer eller vises i en frame på en anden side.
        http.headers(headers -> headers.contentSecurityPolicy(policy ->
                policy.policyDirectives("default-src 'none'; frame-ancestors 'none'")));
    }

    public static void validatePlainText(String value, String field) {
        // Chatten accepterer almindelig tekst. En HTML-klient skal også vise data som tekst.
        if (value.contains("<") || value.contains(">")) {
            throw new IllegalArgumentException(field + " must not contain < or >");
        }
        
        // Bevar den eksisterende regel: linjeskift og tabulator er tilladt, andre kontroltegn afvises.
        if (value.codePoints().anyMatch(character ->
                Character.isISOControl(character) && character != '\n' && character != '\t')) {
            throw new IllegalArgumentException(field + " contains unsupported control characters");
        }
    }
}

package p5_security.xss;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

// Samler browserens sikkerhedsheaders som et ekstra lag mod XSS.
// XSS opstår, når indhold fra en angriber bliver kørt som kode i browseren.
// Headerne erstatter ikke sikker håndtering af input og visning af brugerdata.
public final class XssProtection {
    private XssProtection() { }

    public static void configure(HttpSecurity http) throws Exception {
        // Content-Security-Policy (CSP) fortæller browseren, hvilke ressourcer den må indlæse.
        // default-src 'none': blokerer som udgangspunkt ressourcer, fx scripts, billeder og stylesheets.
        // frame-ancestors 'none': forhindrer, at svaret indlejres i en frame på en anden side.
        // Det forhindrer andre sider i at vise svaret i en ramme og narre brugeren til at klikke på det.
        // Denne regel beskytter ikke i sig selv mod XSS.
        // Spring Security tilføjer også som standard X-Content-Type-Options: nosniff,
        // så browseren ikke forsøger at fortolke fx JSON som en anden indholdstype.
        http.headers(headers -> headers.addHeaderWriter(
                new DelegatingRequestMatcherHeaderWriter(
                        // Tilføj kun denne CSP til /graphql, som returnerer API-data.
                        // GraphiQL er en HTML-side, der kræver scripts, og får derfor ikke denne CSP.
                        request -> "/graphql".equals(request.getServletPath()),
                        // Skriv politikken som en HTTP-header på svaret.
                        new StaticHeadersWriter("Content-Security-Policy",
                                "default-src 'none'; frame-ancestors 'none'"))));
    }
}

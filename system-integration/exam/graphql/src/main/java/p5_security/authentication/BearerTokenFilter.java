package p5_security.authentication;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;

@Component
// Kører én gang pr. request og kontrollerer bearer-tokenet før GraphQL-controllerne.
public class BearerTokenFilter extends OncePerRequestFilter {
    private final AuthenticationService authentication;
    private final String allowedOrigin;

    public BearerTokenFilter(AuthenticationService authentication, @Value("${server.port}") int port) {
        this.authentication = authentication;
        // Brug samme port som serveren, der er konfigureret i Main.
        this.allowedOrigin = "http://localhost:" + port;
    }
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Kontrollerne nedenfor gælder kun GraphQL-endpointet.
        if ("/graphql".equals(request.getServletPath())) {
            // GraphQL-kald skal bruge POST. Andre metoder får HTTP 405.
            if (!"POST".equals(request.getMethod())) {
                response.sendError(405); return;
            }

            // Requestens indhold skal være JSON. Manglende eller forkert type giver HTTP 415.
            String contentType = request.getContentType();
            try {
                if (contentType == null || !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType))) {
                    response.sendError(415); return;
                }
            } catch (org.springframework.http.InvalidMediaTypeException exception) {
                // Afvis også en Content-Type-header med ugyldig syntaks.
                response.sendError(415); return;
            }

            // Hvis browseren sender Origin, skal den matche vores lokale adresse.
            // Kald fra andre origins får HTTP 403 (Forbidden).
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.equals(allowedOrigin)) {
                response.sendError(403); return;
            }

            // Klienten sender tokenet i headeren: Authorization: Bearer <token>.
            // Uden header fortsætter kaldet anonymt; beskyttede mutationer kræver login.
            String header = request.getHeader("Authorization");

            if (header != null) {
                // Forvent præfikset på 7 tegn og vores token på 43 tegn. Ellers HTTP 401.
                if (!header.startsWith("Bearer ") || header.length() != 50) {
                    response.sendError(401); return;
                }
                
                // Fjern præfikset, og kontrollér tokenets hash, udløbstid og bruger.
                String token = header.substring(7);
                var user = authentication.authenticate(token);

                if (user.isEmpty()) { response.sendError(401); return; }

                // Opret Spring Securitys loginoplysninger med brugernavn og rollen USER.
                // Tokenet gemmes som credentials, så logout kan tilbagekalde det.
                var principal = new UsernamePasswordAuthenticationToken(user.get().getUsername(), token,
                        List.of(new SimpleGrantedAuthority("ROLE_USER")));

                // Gør brugeren tilgængelig for adgangskontrol, fx @PreAuthorize.
                SecurityContextHolder.getContext().setAuthentication(principal);
            }
        }
        
        // Send requesten videre til næste filter og derefter endpointet.
        chain.doFilter(request, response);
    }
}

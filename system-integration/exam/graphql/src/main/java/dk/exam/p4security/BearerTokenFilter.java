package dk.exam.p4security;

import dk.exam.p3service.AuthenticationService;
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

@Component
public class BearerTokenFilter extends OncePerRequestFilter {
    private final AuthenticationService authentication;

    public BearerTokenFilter(AuthenticationService authentication) { this.authentication = authentication; }
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("/graphql".equals(request.getServletPath())) {
            if (!"POST".equals(request.getMethod())) {
                response.sendError(405); return;
            }
            String contentType = request.getContentType();
            try {
                if (contentType == null || !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType))) {
                    response.sendError(415); return;
                }
            } catch (org.springframework.http.InvalidMediaTypeException exception) {
                response.sendError(415); return;
            }
            // This project has no browser frontend: reject cross-origin browser requests.
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.equals("http://localhost:8080")) {
                response.sendError(403); return;
            }
            String header = request.getHeader("Authorization");
            if (header != null) {
                if (!header.startsWith("Bearer ") || header.length() != 50) {
                    response.sendError(401); return;
                }
                String token = header.substring(7);
                var user = authentication.authenticate(token);
                if (user.isEmpty()) { response.sendError(401); return; }
                var principal = new UsernamePasswordAuthenticationToken(user.get().getUsername(), token,
                        List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(principal);
            }
        }
        chain.doFilter(request, response);
    }
}

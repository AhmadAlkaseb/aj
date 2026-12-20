package p3_controller;

import com.netflix.graphql.dgs.*;
import p5_security.authentication.AuthenticationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;

@DgsComponent
public class AuthController {
    private final AuthenticationService authentication;

    public AuthController(AuthenticationService authentication) { this.authentication = authentication; }

    @DgsMutation
    public String login(@InputArgument("username") String username, @InputArgument("password") String password) {
        return authentication.login(username, password);
    }
    
    @DgsMutation
    @PreAuthorize("isAuthenticated()")
    public boolean logout() {
        var context = SecurityContextHolder.getContext();
        boolean deleted = authentication.logout((String) context.getAuthentication().getCredentials());
        SecurityContextHolder.clearContext();
        return deleted;
    }
}

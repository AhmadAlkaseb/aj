package p5_security;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import p5_security.csrf.CsrfSessionRegistry;
import p5_security.csrf.CsrfController;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;


@Configuration
@EnableWebSecurity
@EnableAutoConfiguration(exclude = UserDetailsServiceAutoConfiguration.class)
@Import(CsrfController.class)
public class SecurityConfig {
    @Bean
    CsrfSessionRegistry csrfSessions() {
        return new CsrfSessionRegistry();
    }

    @Bean
    ServletListenerRegistrationBean<CsrfSessionRegistry> sessionListener(CsrfSessionRegistry sessions) {
        // Fjern også sessionen fra gRPC-oversigten, når HTTP-sessionen udløber eller lukkes.
        return new ServletListenerRegistrationBean<>(sessions);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CsrfProtection.configure(http);
        XssProtection.configure(http);
        return http
                // Sessionen bruges kun til CSRF, ikke til at gemme et brugerlogin.
                .securityContext(context -> context.requireExplicitSave(true))
                .requestCache(cache -> cache.disable())
                // Alle må hente en anonym session. Ingen brugernavne eller passwords kræves.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/csrf", "/error").permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}

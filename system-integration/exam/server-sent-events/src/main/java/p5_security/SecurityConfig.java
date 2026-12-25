package p5_security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CsrfProtection.configure(http);
        XssProtection.configure(http);
        return http
                .authorizeHttpRequests(auth -> auth
                        // Alle må hente en anonym session. Controlleren kontrollerer abonnementets ejer.
                        .requestMatchers(HttpMethod.GET, "/csrf", "/api/rooms/events").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/rooms/subscriptions").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}

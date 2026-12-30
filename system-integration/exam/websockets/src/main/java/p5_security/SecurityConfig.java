package p5_security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;

@Configuration
public class SecurityConfig {
    // Spring bruger denne filterkæde til at kontrollere HTTP-forespørgsler.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Alle adresser kan tilgås uden login.
        http.authorizeHttpRequests(requests -> requests
                .anyRequest().permitAll());

        // Saml opsætningen her; de konkrete regler ligger i hver sin sikkerhedsklasse.
        CsrfProtection.configure(http);
        XssProtection.configure(http);

        return http.build();
    }
}

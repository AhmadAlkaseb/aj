package p5_security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;

// Fortæller Spring, at klassen indeholder opsætning.
@Configuration
public class SecurityConfig {
    // Spring bruger metoden til at oprette sikkerhedskontrollerne for HTTP-kald.
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Alle må kalde vores adresser uden login. CSRF-kontrollen gælder stadig.
        http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());

        // Slår kontrollen af CSRF-token til.
        CsrfProtection.configure(http);

        // Tilføjer browserregler, der begrænser scripts og indlejring i andre sider.
        XssProtection.configure(http);
        
        // Samler opsætningen, så Spring kan bruge den.
        return http.build();
    }
}

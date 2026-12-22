package p5_security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;
import org.springframework.security.web.firewall.StrictHttpFirewall;

@Configuration
public class SecurityConfig {

    // Både /csrf og WebSocket-handshaket bruger GET over HTTP/1.1.
    @Bean
    public StrictHttpFirewall httpFirewall() {
        StrictHttpFirewall firewall = new StrictHttpFirewall();
        firewall.setAllowedHttpMethods(List.of("GET"));
        return firewall;
    }

    // Spring bruger denne filterkæde til at kontrollere HTTP-forespørgsler.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(requests -> requests
                // Disse adresser kan tilgås uden login.
                // WebSocket-beskeder kontrolleres efterfølgende af ChatHandler.
                .requestMatchers("/csrf", "/ws/chat").permitAll()
                // Alle andre HTTP-adresser afvises.
                .anyRequest().denyAll());

        // Saml opsætningen her; de konkrete regler ligger i hver sin sikkerhedsklasse.
        CsrfProtection.configure(http);
        XssProtection.configure(http);

        return http.build();
    }
}

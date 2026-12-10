package app.chat.p3_security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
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

        // Beholder CSRF-beskyttelsen aktiv og gør sessionens token tilgængeligt
        // som en request-attribut for controlleren og handshake-interceptoren.
        // WebSocket-tokenet kontrolleres i første besked af ChatHandler.
        http.csrf(csrf -> csrf
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()));

        // Fortæller browseren, at svaret ikke må indlæse ressourcer
        // eller vises i en frame på en anden side.
        http.headers(headers -> headers
                .contentSecurityPolicy(policy -> policy
                        .policyDirectives("default-src 'none'; frame-ancestors 'none'")));

        return http.build();
    }
}

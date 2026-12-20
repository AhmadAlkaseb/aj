package p5_security;

import org.springframework.context.annotation.*;
import p5_security.authentication.BearerTokenFilter;
import p5_security.csrf.CsrfProtection;
import p5_security.xss.XssProtection;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration // Spring indlæser klassen som konfiguration.
@EnableMethodSecurity // Aktiverer adgangskontrol med fx @PreAuthorize på controller-metoder.
public class SecurityConfig {
    // Opret en fælles PasswordEncoder, som bruges til at hashe og kontrollere passwords.
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    // Samler de sikkerhedsfiltre, som behandler HTTP-kald før controllerne.
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, BearerTokenFilter tokens) throws Exception {
        // Kræv et gyldigt CSRF-token ved POST og andre ændrende HTTP-metoder.
        CsrfProtection.configure(http);

        // Tilføj browserens sikkerhedsheaders via den separate XSS-konfiguration.
        XssProtection.configure(http);
        return http
                // Spring Security gemmer ikke brugerens login i sessionen.
                // Bearer-tokenet kontrolleres ved hvert kald. CSRF-tokenet har sin egen session.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Gem ikke afviste requests i sessionen til genafspilning efter login.
                .requestCache(cache -> cache.disable())

                // Disse endpoints kan nås uden login; alle andre adresser afvises.
                // permitAll fjerner ikke CSRF-kontrollen eller kontrollen af et medsendt bearer-token.
                // Beskyttede GraphQL-mutationer kræver stadig login via @PreAuthorize.
                .authorizeHttpRequests(access -> access.requestMatchers("/csrf", "/graphql", "/graphiql", "/graphiql/**", "/error").permitAll().anyRequest().denyAll())
                
                // Placér vores tokenkontrol før Spring Securitys filter til brugernavn/password.
                .addFilterBefore(tokens, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
    
    // Filteret er allerede tilføjet til SecurityFilterChain ovenfor.
    // Slå automatisk registrering som almindeligt servlet-filter fra, så det ikke registreres to steder.
    @Bean
    FilterRegistrationBean<BearerTokenFilter> disableDuplicateFilter(BearerTokenFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}

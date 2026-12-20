package p5_security.csrf;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CsrfProtectionTest {
    @Configuration
    @EnableWebSecurity
    @EnableWebMvc
    static class TestConfig {
        @Bean
        CsrfController controller() { return new CsrfController(); }

        @Bean
        SecurityFilterChain chain(HttpSecurity http) throws Exception {
            CsrfProtection.configure(http);
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
        }
    }

    @Test
    void postRequiresTokenFromTheSameSession() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context)
                    .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
            mvc.perform(post("/csrf")).andExpect(status().isForbidden());
            var response = mvc.perform(get("/csrf")).andExpect(status().isOk()).andReturn();
            var session = (MockHttpSession) response.getRequest().getSession(false);
            var json = new ObjectMapper().readTree(response.getResponse().getContentAsString());
            String header = json.get("headerName").asText();
            String token = json.get("token").asText();
            // Et gyldigt token passerer CSRF-kontrollen og når MVC, som kun tillader GET her.
            mvc.perform(post("/csrf").session(session).header(header, token))
                    .andExpect(status().isMethodNotAllowed());
            mvc.perform(post("/csrf").session(session).header(header, "forkert"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/csrf").header(header, token))
                    .andExpect(status().isForbidden());
        }
    }
}

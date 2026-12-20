package p3_controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GraphiqlController {
    // Vores GraphiQL-side sender automatisk CSRF-tokenet med sine GraphQL-kald.
    @GetMapping(value = "/graphiql", produces = "text/html")
    public Resource graphiql() {
        return new ClassPathResource("graphiql.html");
    }
}

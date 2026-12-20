

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import java.util.Map;

@SpringBootApplication(scanBasePackages = {"p1_persistence", "p2_dao", "p3_controller", "p5_security"})
@EntityScan("p1_persistence.model")
@EnableJpaRepositories("p2_dao")
public class Main {
    public static void main(String[] args) {
        int port = 8081;
        SpringApplication application = new SpringApplication(Main.class);
        application.setDefaultProperties(Map.of("server.port", port));
        application.run(args);

        // Åbn http://localhost:8081/graphiql på localhost med porten angivet ovenfor.

        // Hent alle bøger
        /*
        {
          books {
            id
            title
            author
          }
        }
        */

        // Hent en bog
        /*
        {
          book(id: "1") {
            id
            title
            author
          }
        }
        */

        // Login
        /*
        mutation {
          login(username: "student", password: "ExamPassword123!") 
        }
        */

        // Sæt i headers
        /*
        {
             "Authorization": "Bearer dit-token"
        }
        */

        // Opret en bog
        /*
        mutation {
          createBook(title: "Ny bog", author: "Forfatter") {
            id
            title
            author
          }
        }
        */

        // Slet en bog
        /*
        mutation {
          deleteBook(id: "1")
        }
        */

        // Logout
        /*
        mutation {
          logout
        }
        */
    }
}

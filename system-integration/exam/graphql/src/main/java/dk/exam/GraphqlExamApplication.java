package dk.exam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "dk.exam")
@EntityScan("dk.exam.p1model")
@EnableJpaRepositories("dk.exam.p2repository")
public class GraphqlExamApplication {
    public static void main(String[] args) {
        SpringApplication.run(GraphqlExamApplication.class, args);

        // http://localhost:8080/graphiql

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

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {"p2_dao", "p3_controller", "p4_sse", "p5_security"})
@EnableScheduling
public class Main {
    public static void main(String[] args) {
        int port = 8081;
        new SpringApplicationBuilder(Main.class).properties("server.port=" + port).run(args);
    }
}

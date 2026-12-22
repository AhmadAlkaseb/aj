import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"p2_dao", "p3_controller", "p4_websocket", "p5_security"})
public class Main {

    public static void main(String[] args) {
        int port = 443;
        String origin = port == 443 ? "https://localhost" : "https://localhost:" + port;

        new SpringApplicationBuilder(Main.class)
                .properties("server.port=" + port, "chat.allowed-origins=" + origin)
                .run(args);
    }
}

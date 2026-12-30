import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"p2_dao", "p3_controller", "p4_websocket", "p5_security"})
public class Main {

    public static void main(String[] args) {
        // Starter serveren på port 443 og tillader WebSocket-kald fra https://localhost.
        new SpringApplicationBuilder(Main.class)
                .properties("server.port=443", "chat.allowed-origins=https://localhost")
                .run(args);
    }
}

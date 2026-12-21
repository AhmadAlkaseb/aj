import p1_persistence.DatabaseConfig;
import p2_dao.ChatRoomRepository;
import p2_dao.MessageRepository;
import p3_controller.ChatController;
import p4_grpc.ChatGrpcService;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import org.springframework.boot.SpringApplication;
import p5_security.SecurityConfig;
import p5_security.csrf.CsrfSessionInterceptor;
import p5_security.csrf.CsrfSessionRegistry;
import java.net.InetSocketAddress;
import java.util.Map;

public class Main {
    // HTTP og gRPC bruger hver sin port. Client læser de samme værdier herfra.
    public static final int GRPC_PORT = Integer.parseInt(System.getenv().getOrDefault("GRPC_PORT", "50051"));
    public static final int HTTP_PORT = Integer.parseInt(System.getenv().getOrDefault("HTTP_PORT", "8082"));

    public static void main(String[] args) throws Exception {
        SpringApplication sessionApplication = new SpringApplication(SecurityConfig.class);
        sessionApplication.setDefaultProperties(Map.of(
                "server.port", HTTP_PORT,
                "server.address", "127.0.0.1",
                "server.servlet.session.cookie.http-only", true,
                "server.servlet.session.cookie.same-site", "strict",
                "server.servlet.session.cookie.name", "GRPC_SESSION",
                "spring.application.name", "grpc-session"));
        var sessionServer = sessionApplication.run(args);
        try {
            DatabaseConfig databaseConfig = new DatabaseConfig();

            ChatRoomRepository chatRoomRepository = new ChatRoomRepository(databaseConfig);
            MessageRepository messageRepository = new MessageRepository(databaseConfig);
            ChatController chatService = new ChatController(chatRoomRepository, messageRepository);
            ChatGrpcService grpcService = new ChatGrpcService(chatService);

            // Lokal eksamensdemo: begge servere lytter kun på denne computer.
            // Ved fjernadgang skal HTTP og gRPC bruge TLS.
            io.grpc.Server server = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", GRPC_PORT))
                    .intercept(new CsrfSessionInterceptor(sessionServer.getBean(CsrfSessionRegistry.class)))
                    .addService(grpcService)
                    .build()
                    .start();

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                server.shutdown();
                sessionServer.close();
            }));
            try {
                server.awaitTermination();
            } finally {
                server.shutdownNow();
            }
        } finally {
            sessionServer.close();
        }
    }
}

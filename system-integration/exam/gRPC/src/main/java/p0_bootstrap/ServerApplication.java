package p0_bootstrap;

import p1_persistence.DatabaseConfig;
import p2_dao.ChatRoomRepository;
import p2_dao.MessageRepository;
import p3_controller.ChatController;
import p4_grpc.ChatGrpcService;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import p5_security.SecurityConfig;
import p5_security.csrf.CsrfSessionInterceptor;
import p5_security.csrf.CsrfSessionRegistry;
import java.net.InetSocketAddress;
import java.util.Map;

public class ServerApplication {
    // HTTP og gRPC bruger hver sin port. Terminaleksempler findes i README.md.
    public static final int GRPC_PORT = Integer.parseInt(System.getenv().getOrDefault("GRPC_PORT", "50051"));
    public static final int HTTP_PORT = Integer.parseInt(System.getenv().getOrDefault("HTTP_PORT", "8082"));

    public static void run(String[] args) throws Exception {
        try (var httpServer = startHttpServer(args)) {
            Server grpcServer = startGrpcServer(httpServer, createChatService());

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                grpcServer.shutdown();
                httpServer.close();
            }));
            try {
                grpcServer.awaitTermination();
            } finally {
                grpcServer.shutdownNow();
            }
        }
    }

    // HTTP-serveren udsteder session og CSRF-token til gRPC-kaldene.
    private static ConfigurableApplicationContext startHttpServer(String[] args) {
        SpringApplication sessionApplication = new SpringApplication(SecurityConfig.class);
        sessionApplication.setDefaultProperties(Map.of(
                "server.port", HTTP_PORT,
                "server.address", "127.0.0.1",
                "server.servlet.session.cookie.http-only", true,
                "server.servlet.session.cookie.same-site", "strict",
                "server.servlet.session.cookie.name", "GRPC_SESSION",
                "spring.application.name", "grpc-session"));
        return sessionApplication.run(args);
    }

    // Forbind lagene: database -> repositories -> controller -> gRPC-service.
    private static ChatGrpcService createChatService() {
        DatabaseConfig database = new DatabaseConfig();
        ChatRoomRepository rooms = new ChatRoomRepository(database);
        MessageRepository messages = new MessageRepository(database);
        ChatController controller = new ChatController(rooms, messages);
        return new ChatGrpcService(controller);
    }

    // Lokal eksamensdemo: begge servere lytter kun på denne computer.
    private static Server startGrpcServer(
            ConfigurableApplicationContext httpServer, ChatGrpcService chatService)
            throws java.io.IOException {
        var sessions = httpServer.getBean(CsrfSessionRegistry.class);
        return NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", GRPC_PORT))
                .intercept(new CsrfSessionInterceptor(sessions))
                .addService(chatService)
                .build()
                .start();
    }
}

import app.grpc.chat.p2_database.DatabaseConfig;
import app.grpc.chat.p4_repositories.ChatRoomRepository;
import app.grpc.chat.p4_repositories.MessageRepository;
import app.grpc.chat.p5_business.ChatService;
import app.grpc.chat.p6_grpc.ChatGrpcService;
import io.grpc.ServerBuilder;

public class ChatServer {
    public static void main(String[] args) throws Exception {
        DatabaseConfig databaseConfig = new DatabaseConfig();

        ChatRoomRepository chatRoomRepository = new ChatRoomRepository(databaseConfig);
        MessageRepository messageRepository = new MessageRepository(databaseConfig);
        ChatService chatService = new ChatService(chatRoomRepository, messageRepository);
        ChatGrpcService grpcService = new ChatGrpcService(chatService);

        int port = Integer.parseInt(System.getenv().getOrDefault("GRPC_PORT", "50051"));

        io.grpc.Server server = ServerBuilder.forPort(port)
                .addService(grpcService)
                .build()
                .start();

        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown));
        server.awaitTermination();
    }
}

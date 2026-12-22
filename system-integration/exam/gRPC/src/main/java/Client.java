// Se README.md i projektmappen for opstart og brug fra terminalen.

import app.grpc.generated.ChatMessageRequest;
import app.grpc.generated.ChatMessageResponse;
import app.grpc.generated.RoomResponse;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import p6_client.ChatClient;
import p6_client.SessionClient;
import java.net.URI;

import java.util.Scanner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class Client {
    public static void main(String[] args) throws Exception {
        int port = Main.GRPC_PORT;
        ManagedChannel channel = ManagedChannelBuilder
                .forAddress("127.0.0.1", port)
                .usePlaintext()
                .build();

        try (Scanner scanner = new Scanner(System.in);
             SessionClient sessionClient = new SessionClient(URI.create("http://127.0.0.1:" + Main.HTTP_PORT))) {
            var session = sessionClient.openSession();
            ChatClient chatClient = new ChatClient(channel, session);
            String roomId = selectRoom(scanner, chatClient);
            System.out.print("Dit navn: ");
            String sender = scanner.nextLine().trim();

            System.out.println("Skriv /exit for at forlade chatten.");
            chat(scanner, chatClient, roomId, sender);
        } finally {
            channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private static String selectRoom(
            Scanner scanner,
            ChatClient chatClient) {
        System.out.println("1. Opret et nyt chatrum");
        System.out.println("2. Tilslut et eksisterende chatrum");
        System.out.print("Vælg: ");
        String choice = scanner.nextLine().trim();

        if ("1".equals(choice)) {
            System.out.print("Navn på chatrum: ");
            RoomResponse room = chatClient.createRoom(scanner.nextLine().trim());
            System.out.println("Chatrum oprettet. Del dette ID: " + room.getRoomId());
            return room.getRoomId();
        }
        if ("2".equals(choice)) {
            System.out.print("Chatrummets ID: ");
            return scanner.nextLine().trim();
        }
        throw new IllegalArgumentException("Vælg 1 eller 2.");
    }

    private static void chat(
            Scanner scanner,
            ChatClient chatClient,
            String roomId,
            String sender) throws InterruptedException {
        CountDownLatch streamClosed = new CountDownLatch(1);
        AtomicBoolean streamFailed = new AtomicBoolean(false);
        StreamObserver<ChatMessageRequest> requests = chatClient.openChat(new StreamObserver<>() {
                    @Override
                    public void onNext(ChatMessageResponse response) {
                        System.out.println("\n" + response.getSender() + ": " + response.getContent());
                    }

                    @Override
                    public void onError(Throwable error) {
                        streamFailed.set(true);
                        System.err.println("\nChatforbindelsen fejlede: " + error.getMessage());
                        streamClosed.countDown();
                    }

                    @Override
                    public void onCompleted() {
                        streamClosed.countDown();
                    }
                });

        System.out.println("Skriv din første besked for at tilslutte chatrummet.");
        while (!streamFailed.get() && scanner.hasNextLine()) {
            System.out.print("> ");
            String content = scanner.nextLine();
            if ("/exit".equalsIgnoreCase(content.trim())) {
                break;
            }
            if (content.isBlank()) {
                System.out.println("Beskeden må ikke være tom.");
                continue;
            }
            requests.onNext(ChatMessageRequest.newBuilder()
                    .setRoomId(roomId)
                    .setSender(sender)
                    .setContent(content)
                    .build());
        }

        if (!streamFailed.get()) {
            requests.onCompleted();
        }
        if (!streamClosed.await(5, TimeUnit.SECONDS) && !streamFailed.get()) {
            throw new IllegalStateException("Serveren lukkede ikke chatforbindelsen.");
        }
    }
}

import com.fasterxml.jackson.databind.JsonNode;
import p6_client.ChatClient;
import java.net.URI;
import java.util.Scanner;

public class Client {
    private static final int MAX_SENDER_LENGTH = 80;

    // Opstart og forbindelse

    public static void main(String[] args) {
        String serverAddress = System.getenv().getOrDefault("CHAT_SERVER_URL", "https://localhost");

        try (Scanner scanner = new Scanner(System.in);
             ChatClient client = new ChatClient(Client::printChatMessage, System.err::println)) {
            // Henter CSRF-token, åbner WebSocket og venter på serverens godkendelse.
            client.connect(URI.create(serverAddress));
            System.out.println("Forbundet til " + serverAddress);

            String roomId = selectRoom(scanner, client);
            if (roomId == null) {
                return;
            }

            String sender = readSenderName(scanner);
            if (sender == null) {
                return;
            }

            runChat(scanner, client, roomId, sender);
        } catch (Exception error) {
            System.err.println("Klienten kunne ikke køre: " + errorMessage(error));
        }
    }

    // Menu og valg af chatrum

    private static String selectRoom(Scanner scanner, ChatClient client) {
        while (client.isOpen()) {
            try {
                String choice = readInput(scanner,
                        "1. Opret et nyt chatrum\n2. Tilslut et eksisterende chatrum\nVælg: ");
                if (choice == null) {
                    return null;
                }

                switch (choice.trim()) {
                    case "1" -> {
                        if (!createRoom(scanner, client)) {
                            return null;
                        }
                    }
                    case "2" -> {
                        return joinRoom(scanner, client);
                    }
                    default -> System.out.println("Vælg 1 eller 2.");
                }
            } catch (Exception error) {
                System.err.println(errorMessage(error));
            }
        }
        return null;
    }

    private static boolean createRoom(Scanner scanner, ChatClient client) throws Exception {
        String name = readInput(scanner, "Navn på chatrum: ");
        if (name == null) {
            return false;
        }

        String roomId = client.createRoom(name.trim()).required("room_id").asText();
        System.out.println("Chatrum oprettet. Del dette ID: " + roomId);
        System.out.println("Vælg 2 for at tilslutte rummet med dette ID.");
        return true;
    }

    private static String joinRoom(Scanner scanner, ChatClient client) throws Exception {
        String roomId = readInput(scanner, "Chatrummets ID: ");
        if (roomId == null) {
            return null;
        }

        roomId = roomId.trim();
        client.joinRoom(roomId);
        return roomId;
    }

    // Valg af navn og afsendelse af chatbeskeder

    private static String readSenderName(Scanner scanner) {
        while (true) {
            String sender = readInput(scanner, "Dit navn (1-80 tegn, uden < og >): ");
            if (sender == null) {
                return null;
            }

            sender = sender.trim();
            if (!sender.isBlank() && sender.length() <= MAX_SENDER_LENGTH
                    && !sender.contains("<") && !sender.contains(">")) {
                return sender;
            }
        }
    }

    private static void runChat(Scanner scanner, ChatClient client, String roomId, String sender) {
        System.out.println("Tilsluttet rum " + roomId + ". Skriv /exit for at afslutte.");

        while (client.isOpen()) {
            String content = readInput(scanner, "> ");
            if (content == null || "/exit".equalsIgnoreCase(content.trim())) {
                return;
            }
            if (content.isBlank()) {
                continue;
            }

            try {
                client.chat(roomId, sender, content);
            } catch (Exception error) {
                System.err.println(errorMessage(error));
            }
        }
    }

    // Hjælpemetoder til input, visning og fejl

    private static String readInput(Scanner scanner, String prompt) {
        System.out.print(prompt);
        // null betyder, at terminalens input er afsluttet.
        return scanner.hasNextLine() ? scanner.nextLine() : null;
    }

    private static void printChatMessage(JsonNode message) {
        System.out.println("\n" + message.path("sender").asText()
                + ": " + message.path("content").asText());
    }

    private static String errorMessage(Throwable error) {
        // Find den oprindelige fejl, hvis den er pakket ind i andre exceptions.
        while (error.getCause() != null) {
            error = error.getCause();
        }
        return error.getMessage();
    }
}

import p6_client.ChatClient;
import java.net.URI;
import java.util.Scanner;

public class Client {
    public static void main(String[] args) {
        String address = System.getenv().getOrDefault("CHAT_SERVER_URL", "https://localhost");
        try (Scanner scanner = new Scanner(System.in);
             ChatClient client = new ChatClient(
                     message -> System.out.println("\n" + message.path("sender").asText()
                             + ": " + message.path("content").asText()),
                     System.err::println)) {
            // Henter automatisk CSRF-token og sessionscookie fra /csrf,
            // åbner WebSocket og sender tokenet til serverens kontrol.
            // Metoden returnerer først, når serveren har accepteret tokenet.
            client.connect(URI.create(address));
            System.out.println("Forbundet til " + address);
            String room = null;
            while (room == null && client.isOpen()) {
                try {
                    System.out.print("1. Opret et nyt chatrum\n2. Tilslut et eksisterende chatrum\nVælg: ");
                    if (!scanner.hasNextLine()) return;
                    String choice = scanner.nextLine().trim();
                    String selected;
                    if ("1".equals(choice)) {
                        System.out.print("Navn på chatrum: ");
                        if (!scanner.hasNextLine()) return;
                        selected = client.createRoom(scanner.nextLine().trim()).required("room_id").asText();
                        System.out.println("Chatrum oprettet. Del dette ID: " + selected);
                        System.out.println("Vælg 2 for at tilslutte rummet med dette ID.");
                        continue;
                    } else if ("2".equals(choice)) {
                        System.out.print("Chatrummets ID: ");
                        if (!scanner.hasNextLine()) return;
                        selected = scanner.nextLine().trim();
                    } else {
                        System.out.println("Vælg 1 eller 2.");
                        continue;
                    }
                    client.joinRoom(selected);
                    room = selected;
                } catch (Exception error) {
                    System.err.println(message(error));
                }
            }
            if (room == null) return;
            String sender = "";
            while (sender.isBlank() || sender.length() > 80 || sender.contains("<") || sender.contains(">")) {
                System.out.print("Dit navn (1-80 tegn, uden < og >): ");
                if (!scanner.hasNextLine()) return;
                sender = scanner.nextLine().trim();
            }
            System.out.println("Tilsluttet rum " + room + ". Skriv /exit for at afslutte.");
            while (client.isOpen()) {
                System.out.print("> ");
                if (!scanner.hasNextLine()) break;
                String content = scanner.nextLine();
                if ("/exit".equalsIgnoreCase(content.trim())) break;
                if (content.isBlank()) continue;
                try {
                    client.chat(room, sender, content);
                } catch (Exception error) {
                    System.err.println(message(error));
                }
            }
        } catch (Exception error) {
            System.err.println("Klienten kunne ikke køre: " + message(error));
        }
    }

    private static String message(Throwable error) {
        while (error.getCause() != null) error = error.getCause();
        return error.getMessage();
    }
}

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import p6_client.SseClient;

public class Client {
    public static void main(String[] args) throws Exception {
        URI server = URI.create(System.getenv().getOrDefault("SSE_SERVER_URL", "http://localhost:8081"));
        var json = new ObjectMapper();

        try (var client = new SseClient(server)) {
            Runtime.getRuntime().addShutdownHook(new Thread(client::close));
            System.out.println("Lytter efter chatrum fra " + server + ". Afslut med Ctrl+C.");

            // Session, CSRF-token og POST af abonnementet håndteres automatisk af klienten.
            client.listen(event -> {
                try {
                    // JSON vises som tekst. HTML i et rumnavn bliver aldrig fortolket som en side.
                    // Udskriv en tom linje efterfulgt af SSE-eventens navn, fx "rooms".
                    System.out.println("\nEvent: " + event.name());
                    
                    // Læs eventens data som JSON, og udskriv det med indrykning og linjeskift.
                    System.out.println(json.readTree(event.data()).toPrettyString());

                } catch (java.io.IOException error) {
                    System.err.println("Kunne ikke læse eventets JSON: " + error.getMessage());
                }
            });
        }
    }
}

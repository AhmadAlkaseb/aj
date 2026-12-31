import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

class RoomApiTest {
    private static final String SERVER = System.getenv().getOrDefault("SSE_SERVER_URL", "http://localhost:8081");

    // ------------------------------ Positive tests ------------------------------

    @Test
    @DisplayName("GET /api/rooms/events returnerer en rooms-event med chatrum.")
    void shouldReceiveRoomsFromSseEndpoint() {
        // Given: Session og abonnement er kun opsætning, ikke selvstændige tests.
        Response session = fetchCsrf();
        String subscriptionId = createSubscription(session).path("subscriptionId");

        http().cookies(session.cookies())
                .queryParam("subscriptionId", subscriptionId)
                .accept("text/event-stream")
                
                // Læs kun første event, så testen ikke venter på, at SSE-strømmen slutter.
                .filter(new FirstSseEventFilter())
                
                // When: Åbn det konkrete SSE-endpoint med HTTP GET.
                .when().get("/api/rooms/events")

                // Then: Kontrollér status, svartype og den første event.
                .then().statusCode(200)
                
                // Statuslinjen fra serverens rigtige HTTP-svar viser protokolversionen.
                .statusLine(startsWith("HTTP/1.1"))
                .contentType("text/event-stream")
                .body(containsString("event:rooms"))
                .body(containsString("data:["));
    }

    // ------------------------------ Negative tests ------------------------------

    @Test
    @DisplayName("GET /api/rooms/events afviser ukendte abonnementer og andre sessioners abonnementer.")
    void shouldRejectUnknownAndForeignSubscriptions() {
        // Given
        Response owner = fetchCsrf();
        String id = createSubscription(owner).path("subscriptionId");
        Response other = fetchCsrf();

        // When / Then: Et abonnement kan ikke åbnes uden sin session.
        http().queryParam("subscriptionId", id)
                .when().get("/api/rooms/events").then().statusCode(403);

        // En anden session må heller ikke åbne abonnementet.
        http().cookies(other.cookies()).queryParam("subscriptionId", id)
                .when().get("/api/rooms/events").then().statusCode(403);

        // Et ukendt abonnement afvises, selvom sessionen er gyldig.
        http().cookies(owner.cookies()).queryParam("subscriptionId", UUID.randomUUID().toString())
                .when().get("/api/rooms/events").then().statusCode(403);
    }

    // ------------------------------ Hjælpemetoder ------------------------------

    private RequestSpecification http() {
        return given().baseUri(SERVER);
    }

    private Response fetchCsrf() {
        // Nødvendig opsætning til abonnements-kaldet, ikke en selvstændig CSRF-test.
        return http().when().get("/csrf").then().statusCode(200)
                .extract().response();
    }

    private Response createSubscription(Response csrf) {
        return http().cookies(csrf.cookies()).header(csrf.path("headerName"), csrf.<String>path("token"))
                .when().post("/api/rooms/subscriptions").then().statusCode(201)
                .body("subscriptionId", not(blankOrNullString())).extract().response();
    }

}

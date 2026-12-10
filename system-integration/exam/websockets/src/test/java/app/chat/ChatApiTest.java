package app.chat;

import app.chat.support.BaseApiTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Tester API'et mod en rigtig server. BaseApiTest håndterer opstart og oprydning.
class ChatApiTest extends BaseApiTest {

    // Positive tests

    // Et nyt besøg skal give et token og en sikker sessionscookie, som ikke caches.
    @Test
    @DisplayName("GET /csrf returns a token and a secure session cookie.")
    void shouldReturnCsrfTokenAndSessionCookie() {
        given()
                .when().get("/csrf")
                .then().statusCode(200)
                .body("token", instanceOf(String.class))
                .body("token", not(blankOrNullString()))
                .header("Cache-Control", equalTo("no-store"))
                .header("Set-Cookie", containsString("JSESSIONID="))
                .header("Set-Cookie", containsStringIgnoringCase("Secure"))
                .header("Set-Cookie", containsStringIgnoringCase("HttpOnly"))
                .statusLine(startsWith("HTTP/1.1"));
    }

    @Test
    @DisplayName("GET /ws/chat opens a WebSocket and accepts the session's CSRF token.")
    void shouldOpenWebSocketAndAcceptCsrfToken() throws Exception {
        // Åbn forbindelsen med sessionen fra /csrf, og kontrollér HTTP-opgraderingen.
        var socket = connectWebSocket("/ws/chat");

        assertThat(socket.method()).isEqualTo("GET");
        assertThat(socket.httpVersion()).isEqualTo("HTTP/1.1");
        assertThat(socket.handshakeStatus()).isEqualTo(101);

        // Tokenet bekræftes i første besked; requestId skal følge med i svaret.
        socket.authenticate("auth-test")
                .body("type", equalTo("authenticated"))
                .body("requestId", equalTo("auth-test"));

        assertThat(socket.isOpen()).isTrue();
    }

    @Test
    @DisplayName("ChatClient creates a room and joins it in a separate step.")
    void shouldCreateRoomThenJoinIt() throws Exception {
        // Mocken simulerer et rum, som kan oprettes og findes igen.
        var roomId = givenRoom("Mit rum");
        var client = connectedClient();

        var room = client.createRoom("Mit rum");

        assertThat(room.path("room_id").asText()).isEqualTo(roomId.toString());
        

        // Tilslut derefter med ID'et fra oprettelsen, ligesom ved valg 2 i klienten.
        client.joinRoom(room.path("room_id").asText());

        verify(repository).roomExists(roomId);
        assertThat(client.isOpen()).isTrue();
    }

    // Negative tests

    // Et forkert token skal afvises, og serveren skal lukke forbindelsen.
    @Test
    @DisplayName("WebSocket rejects an invalid CSRF token and closes the connection.")
    void shouldRejectInvalidCsrfToken() throws Exception {
        var socket = connectWebSocket("/ws/chat");

        socket.request("authenticate", "bad-token", Map.of("token", "forkert-token"))
                .body("type", equalTo("error"))
                .body("requestId", equalTo("bad-token"))
                .body("payload.code", equalTo("FORBIDDEN"));

        // 1008 betyder brud på forbindelsens regler. Databasen må ikke være kontaktet.
        assertThat(socket.awaitCloseCode()).isEqualTo(1008);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("WebSocket rejects room creation before the CSRF token is confirmed.")
    void shouldRejectRoomCreationBeforeAuthentication() throws Exception {
        var socket = connectWebSocket("/ws/chat");

        // Spring authenticate over: serveren forventer stadig et token i første besked.
        socket.request("createRoom", "no-auth", Map.of("room_name", "Mit rum"))
                .body("type", equalTo("error"))
                .body("requestId", equalTo("no-auth"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("token must be a string"));

        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Room creation rejects blank, oversized and HTML room names.")
    void shouldRejectInvalidRoomNames() throws Exception {
        var socket = connectWebSocket("/ws/chat");
        socket.authenticate("auth").body("type", equalTo("authenticated"));

        // Et navn må ikke være tomt, overstige 100 tegn eller indeholde HTML-tegn.
        socket.request("createRoom", "blank-name", Map.of("room_name", " "))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("room_name is required"));

        socket.request("createRoom", "long-name", Map.of("room_name", "a".repeat(101)))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("room_name must be at most 100 characters"));

        socket.request("createRoom", "html-name", Map.of("room_name", "<script>"))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("room_name must not contain < or >"));

        // Valideringen skal stoppe alle tre forespørgsler før databaseadgangen.
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Joining rejects invalid room IDs and rooms that do not exist.")
    void shouldRejectInvalidAndUnknownRooms() throws Exception {
        // Mocken simulerer, at dette gyldige UUID ikke findes i databasen.
        var missingRoom = UUID.randomUUID();
        when(repository.roomExists(missingRoom)).thenReturn(false);
        var socket = connectWebSocket("/ws/chat");
        socket.authenticate("auth").body("type", equalTo("authenticated"));

        // Forkert format giver INVALID_ARGUMENT; et ukendt UUID giver NOT_FOUND.
        socket.request("joinRoom", "invalid-id", Map.of("room_id", "ikke-et-uuid"))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("room_id must be a UUID"));

        socket.request("joinRoom", "unknown-room", Map.of("room_id", missingRoom.toString()))
                .body("type", equalTo("error"))
                .body("payload.code", equalTo("NOT_FOUND"))
                .body("payload.message", equalTo("Room does not exist"));

        assertThat(socket.isOpen()).isTrue();
    }

    @Test
    @DisplayName("WebSocket rejects unknown operations.")
    void shouldRejectUnknownOperation() throws Exception {
        var socket = connectWebSocket("/ws/chat");
        socket.authenticate("auth").body("type", equalTo("authenticated"));

        // En ukendt beskedtype skal give et forståeligt fejlsvar uden databasekald.
        socket.request("unknownOperation", "unknown-type", Map.of())
                .body("type", equalTo("error"))
                .body("requestId", equalTo("unknown-type"))
                .body("payload.code", equalTo("INVALID_ARGUMENT"))
                .body("payload.message", equalTo("Unknown message type"));

        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("Room creation reports a duplicate room name.")
    void shouldRejectDuplicateRoomName() throws Exception {
        // Simulér databasens unikhedsfejl; denne test bruger ikke rigtig PostgreSQL.
        when(repository.createRoom("Mit rum")).thenThrow(new DuplicateKeyException("Duplicate room"));
        var socket = connectWebSocket("/ws/chat");
        socket.authenticate("auth").body("type", equalTo("authenticated"));

        // Serveren skal oversætte databasefejlen til API-fejlen ALREADY_EXISTS.
        socket.request("createRoom", "duplicate", Map.of("room_name", "Mit rum"))
                .body("type", equalTo("error"))
                .body("requestId", equalTo("duplicate"))
                .body("payload.code", equalTo("ALREADY_EXISTS"))
                .body("payload.message", equalTo("Room name already exists"));

        assertThat(socket.isOpen()).isTrue();
    }
}

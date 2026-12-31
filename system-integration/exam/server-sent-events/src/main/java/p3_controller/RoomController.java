package p3_controller;

import lombok.RequiredArgsConstructor;
import p4_sse.RoomEvents;


import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class RoomController {
    // Nøgle til abonnementets id i HTTP-sessionen. Klassenavnet undgår navnesammenfald med andre sessionsattributter.
    private static final String SUBSCRIPTION = RoomController.class.getName() + ".subscription";
    private final RoomEvents events;

    @PostMapping("/api/rooms/subscriptions")
    public ResponseEntity<Map<String, String>> createSubscription(HttpServletRequest request) {
        // CSRF-filteret har allerede kontrolleret token og sessionscookie før denne metode.
        var session = request.getSession(false);

        // Afvis med HTTP 403, hvis der ikke findes en session at knytte abonnementet til.
        if (session == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        
        // Kun én tråd ad gangen må køre blokken for denne session, så samtidige kald ikke opretter hvert sit abonnement.
        synchronized (session) {
            // Genbrug sessionens abonnement, eller opret og gem et nyt id, hvis det mangler.
            String id = (String) session.getAttribute(SUBSCRIPTION);
            boolean created = id == null;
            if (created) {
                id = UUID.randomUUID().toString();
                session.setAttribute(SUBSCRIPTION, id);
            }
            // Returnér id'et med HTTP 201 ved oprettelse eller HTTP 200 ved genbrug.
            return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                    .body(Map.of("subscriptionId", id));
        }
    }

    @GetMapping(value = "/api/rooms/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@RequestParam String subscriptionId, HttpServletRequest request) throws IOException {
        // Abonnementet lever i HTTP-sessionen. Et id fra en anden session giver ikke adgang.
        var session = request.getSession(false);

        // Afvis med HTTP 403, hvis sessionen mangler, eller det angivne abonnements-id ikke matcher sessionens abonnement.
        if (session == null || !subscriptionId.equals(session.getAttribute(SUBSCRIPTION))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        
        return events.subscribe();
    }
}

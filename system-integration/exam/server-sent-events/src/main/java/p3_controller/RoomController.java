package p3_controller;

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
public class RoomController {
    private static final String SUBSCRIPTION = RoomController.class.getName() + ".subscription";
    private final RoomEvents events;

    public RoomController(RoomEvents events) {
        this.events = events;
    }

    @PostMapping("/api/rooms/subscriptions")
    public ResponseEntity<Map<String, String>> createSubscription(HttpServletRequest request) {
        // CSRF-filteret har allerede kontrolleret token og sessionscookie før denne metode.
        var session = request.getSession(false);
        if (session == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        synchronized (session) {
            String id = (String) session.getAttribute(SUBSCRIPTION);
            boolean created = id == null;
            if (created) {
                id = UUID.randomUUID().toString();
                session.setAttribute(SUBSCRIPTION, id);
            }
            return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                    .body(Map.of("subscriptionId", id));
        }
    }

    @GetMapping(value = "/api/rooms/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@RequestParam String subscriptionId, HttpServletRequest request) throws IOException {
        // Abonnementet lever i HTTP-sessionen. Et id fra en anden session giver ikke adgang.
        var session = request.getSession(false);
        if (session == null || !subscriptionId.equals(session.getAttribute(SUBSCRIPTION))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return events.subscribe();
    }
}

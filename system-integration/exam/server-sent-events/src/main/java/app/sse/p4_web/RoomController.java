package app.sse.p4_web;

import app.sse.p3_business.RoomEvents;


import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class RoomController {
    private final RoomEvents events;

    public RoomController(RoomEvents events) {
        this.events = events;
    }

    @GetMapping(value = "/api/rooms/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe() throws IOException {
        return events.subscribe();
    }
}

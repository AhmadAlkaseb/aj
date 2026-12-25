package p4_sse;

import p2_dao.ChatRoomRepository;


import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class RoomEvents {
    private static final Logger log = LoggerFactory.getLogger(RoomEvents.class);
    private final ChatRoomRepository repository;

    // Husk de rum-id'er, hver klient allerede har modtaget.
    private final Map<SseEmitter, Set<UUID>> clients = new ConcurrentHashMap<>();
    private long lastHeartbeat = System.nanoTime();

    public RoomEvents(ChatRoomRepository repository) {
        this.repository = repository;
    }

    public synchronized SseEmitter subscribe() throws IOException {
        // Læs først, så databasefejl giver et HTTP-fejlsvar, før streaming begynder.
        var rooms = List.copyOf(repository.findAll());
        
        // Forbindelsen holdes åben, så klienten ikke automatisk får hele startlisten igen efter fem minutter.
        var emitter = new SseEmitter(0L);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> { clients.remove(emitter); emitter.complete(); });
        emitter.onError(error -> clients.remove(emitter));
        Set<UUID> sentRooms = new HashSet<>();
        rooms.forEach(room -> sentRooms.add(room.id()));
        clients.put(emitter, sentRooms);
        try {
            emitter.send(SseEmitter.event().name("rooms").reconnectTime(2000).data(rooms));
        } catch (IOException | IllegalStateException error) {
            clients.remove(emitter);
            emitter.completeWithError(error);
            throw error;
        }
        return emitter;
    }

    @Scheduled(fixedDelayString = "${dashboard.poll-interval-ms:2000}")
    public synchronized void publish() {
        if (clients.isEmpty()) return;
        try {
            var rooms = List.copyOf(repository.findAll());
            long now = System.nanoTime();
            boolean heartbeat = now - lastHeartbeat >= TimeUnit.SECONDS.toNanos(15);
            for (var entry : clients.entrySet()) {
                var client = entry.getKey();
                try {
                    var newRooms = rooms.stream()
                            .filter(room -> !entry.getValue().contains(room.id())).toList();
                    if (!newRooms.isEmpty()) {
                        // Efter startlisten sendes kun rum, som denne klient ikke har set før.
                        client.send(SseEmitter.event().name("rooms").data(newRooms));
                        newRooms.forEach(room -> entry.getValue().add(room.id()));
                    } else if (heartbeat) {
                        // SSE-kommentarer holder forbindelsen aktiv uden en ny data-event.
                        // Terminalklienten ignorerer dem, så listen ikke udskrives igen.
                        client.send(SseEmitter.event().comment("keep-alive"));
                    }
                } catch (IOException | IllegalStateException error) {
                    clients.remove(client);
                    client.completeWithError(error);
                }
            }
            if (heartbeat) lastHeartbeat = now;
        } catch (org.springframework.dao.DataAccessException error) {
            log.warn("Kan ikke læse chatrum; lukker SSE-forbindelser, så klienterne kan genforbinde.");
            for (var client : clients.keySet()) client.completeWithError(error);
            clients.clear();
        }
    }
}

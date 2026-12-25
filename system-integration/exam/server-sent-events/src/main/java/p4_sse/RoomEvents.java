package p4_sse;

import p2_dao.ChatRoomRepository;


import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import p1_persistence.model.ChatRoom;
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

    // Husk den seneste liste for hver klient, så nye forbindelser ikke påvirker eksisterende klienter.
    private final Map<SseEmitter, List<ChatRoom>> clients = new ConcurrentHashMap<>();
    private long lastHeartbeat = System.nanoTime();

    public RoomEvents(ChatRoomRepository repository) {
        this.repository = repository;
    }

    public synchronized SseEmitter subscribe() throws IOException {
        // Læs først, så databasefejl giver et HTTP-fejlsvar, før streaming begynder.
        var rooms = List.copyOf(repository.findAll());
        
        var emitter = new SseEmitter(300_000L);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> { clients.remove(emitter); emitter.complete(); });
        emitter.onError(error -> clients.remove(emitter));
        clients.put(emitter, rooms);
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
                    if (!rooms.equals(entry.getValue())) {
                        // Send kun en ny liste, hvis rum er tilføjet, ændret eller slettet.
                        client.send(SseEmitter.event().name("rooms").data(rooms));
                        clients.replace(client, rooms);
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

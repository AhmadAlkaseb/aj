package app.sse.p3_business;

import app.sse.p2_repositories.ChatRoomRepository;


import java.io.IOException;
import java.util.Set;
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
    private final Set<SseEmitter> clients = ConcurrentHashMap.newKeySet();

    public RoomEvents(ChatRoomRepository repository) {
        this.repository = repository;
    }

    public synchronized SseEmitter subscribe() throws IOException {
        // Query first so a database failure produces an HTTP error before streaming starts.
        var rooms = repository.findAll();
        var emitter = new SseEmitter(300_000L);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> { clients.remove(emitter); emitter.complete(); });
        emitter.onError(error -> clients.remove(emitter));
        clients.add(emitter);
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
            var rooms = repository.findAll();
            for (var client : clients) {
                try {
                    // A full snapshot also restores the view after reconnecting.
                    // Regular events keep the connection alive without a separate heartbeat.
                    client.send(SseEmitter.event().name("rooms").data(rooms));
                } catch (IOException | IllegalStateException error) {
                    clients.remove(client);
                    client.completeWithError(error);
                }
            }
        } catch (org.springframework.dao.DataAccessException error) {
            log.warn("Cannot read chat rooms; closing streams so browsers can retry.");
            for (var client : clients) client.completeWithError(error);
            clients.clear();
        }
    }
}

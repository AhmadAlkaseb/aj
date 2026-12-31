package p4_sse;

import lombok.RequiredArgsConstructor;
import p2_dao.ChatRoomRepository;


import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class RoomEvents {
    private final ChatRoomRepository repository;

    // Hver SSE-forbindelse er knyttet til et sæt af rum-id'er, som klienten allerede har fået.
    // ConcurrentHashMap tillader, at callbacks fjerner forbindelser fra andre tråde.
    private final Map<SseEmitter, Set<UUID>> clients = new ConcurrentHashMap<>();

    // Bruges til at måle tiden mellem keep-alive-signaler. nanoTime måler forløbet tid, ikke klokkeslæt.
    private long lastHeartbeat = System.nanoTime();

    // synchronized sikrer, at subscribe() og publish() ikke kører samtidigt på dette serviceobjekt.
    public synchronized SseEmitter subscribe() throws IOException {
        // Læs først, så databasefejl giver et HTTP-fejlsvar, før streaming begynder.
        // List.copyOf laver en kopi af listen, som ikke kan ændres.
        var rooms = List.copyOf(repository.findAll());
        
        // 0L slår emitterens timeout fra. Forbindelsen kan stadig blive lukket af klienten eller netværket.
        var emitter = new SseEmitter(0L);

        // Fjern forbindelsen fra oversigten, når den afsluttes normalt.
        emitter.onCompletion(() -> clients.remove(emitter));

        // Ved timeout fjernes og afsluttes forbindelsen.
        emitter.onTimeout(() -> { clients.remove(emitter); emitter.complete(); });

        // Fjern også forbindelsen, hvis der opstår en fejl i streamingforbindelsen.
        emitter.onError(error -> clients.remove(emitter));
        
        // Gem startlistens rum-id'er, så publish() kun sender nye rum til denne klient.
        Set<UUID> sentRooms = new HashSet<>();
        rooms.forEach(room -> sentRooms.add(room.id()));

        // Registrér forbindelsen sammen med de rum-id'er, der sendes i startlisten.
        clients.put(emitter, sentRooms);

        try {
            // Send hele startlisten som en "rooms"-event.
            // reconnectTime angiver 2000 ms som genforbindelsesinterval for SSE-klienter, der understøtter det.
            emitter.send(SseEmitter.event().name("rooms").reconnectTime(2000).data(rooms));

        } catch (IOException | IllegalStateException error) {
            // Hvis afsendelsen fejler, fjernes forbindelsen og afsluttes med fejlen.
            clients.remove(emitter);
            emitter.completeWithError(error);

            // Send fejlen videre til den kode, der kaldte subscribe().
            throw error;
        }
        // Controlleren returnerer emitteren, så Spring kan holde HTTP-svaret åbent til flere events.
        return emitter;
    }

    // Spring kører metoden gentagne gange og venter det angivne antal millisekunder efter hvert afsluttet kald.
    // Intervallet læses fra dashboard.poll-interval-ms; standarden er 2000 ms.
    @Scheduled(fixedDelayString = "${dashboard.poll-interval-ms:2000}")
    // Bruger samme lås som subscribe(), så de to metoder ikke ændrer klienternes rum-id'er samtidigt.
    public synchronized void publish() {
        // Undgå databasekald, når ingen klienter er tilsluttet.
        if (clients.isEmpty()) return;

        try {
            // Hent rummene én gang til alle klienter, og lav en liste, som ikke kan ændres.
            var rooms = List.copyOf(repository.findAll());

            // Kontrollér, om der er gået mindst 15 sekunder siden sidste heartbeat-runde.
            long now = System.nanoTime();
            boolean heartbeat = now - lastHeartbeat >= TimeUnit.SECONDS.toNanos(15);

            // Hvert opslag indeholder en SSE-forbindelse og de rum-id'er, klienten allerede har fået.
            for (var entry : clients.entrySet()) {
                var client = entry.getKey();

                try {
                    // Behold kun rum, hvis id ikke findes i denne klients sæt af modtagne rum-id'er.
                    var newRooms = rooms.stream()
                            .filter(room -> !entry.getValue().contains(room.id())).toList();

                    if (!newRooms.isEmpty()) {
                        // Efter startlisten sendes kun rum, som denne klient ikke har set før.
                        client.send(SseEmitter.event().name("rooms").data(newRooms));

                        // Registrér rummene efter afsendelse, så de ikke sendes igen ved næste polling.
                        newRooms.forEach(room -> entry.getValue().add(room.id()));
                    } else if (heartbeat) {
                        // Send keep-alive, når heartbeat er aktuelt, og klienten ikke har fået nye rum i denne runde.
                        // SSE-kommentarer holder forbindelsen aktiv uden en ny data-event.
                        // Terminalklienten ignorerer dem, så listen ikke udskrives igen.
                        client.send(SseEmitter.event().comment("keep-alive"));
                    }
                } catch (IOException | IllegalStateException error) {
                    // Fjern og afslut den fejlramte forbindelse. Løkken fortsætter med de øvrige klienter.
                    clients.remove(client);
                    client.completeWithError(error);
                }
            }
            // Start målingen til næste heartbeat-runde fra dette tidspunkt.
            if (heartbeat) lastHeartbeat = now;

        } catch (DataAccessException error) {
            // Ved databasefejl afsluttes alle forbindelser med fejlen, så klienterne kan genforbinde.
            for (var client : clients.keySet()) client.completeWithError(error);
            
            // Ryd oversigten over de gamle forbindelser.
            clients.clear();
        }
    }
}

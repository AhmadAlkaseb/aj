# WebSocket-chat

Start PostgreSQL med `docker compose -f ../compose.yaml up -d`, og start `app.chat.ChatApplication`
fra din IDE eller med `mvn spring-boot:run` i projektmappen.
Serveren bruger kun HTTP/1.1 med HTTPS på port 443 og WebSocket via GET Upgrade.

Start terminalklienten i en anden terminal fra projektmappen:

```powershell
mvn compile exec:java "-Dexec.mainClass=Client"
```

Vælg **1** for at oprette et rum eller **2** for at tilslutte et eksisterende
rum via dets ID. Efter oprettelse vises menuen igen; vælg **2** og indtast det
oprettede rums ID for at tilslutte. Indtast dit navn og skriv beskeder. `/exit` afslutter klienten.
Åbn to klientterminaler og brug samme rums-ID for at afprøve chatten.
Klienten tilslutter rummet med det samme og modtager nye beskeder, også før
du sender din første besked. Tidligere beskeder fra databasen vises ikke.

Klienten henter `/csrf`, beholder sessionscookien og sender tokenet som første
WebSocket-besked. Certifikatet kontrolleres mod
projektets `certs/localhost.p12`; kontrollen af værtsnavnet er aktiv.

Klientindstillinger kan ændres med `CHAT_SERVER_URL` (standard
`https://localhost`), `SSL_KEY_STORE` og `SSL_KEY_STORE_PASSWORD`.
Serverens tilladte origin skal svare til klientens serveradresse.

## Test af HTTP-adresser

```powershell
mvn test
```

Testene er samlet i `src/test/java/app/chat/ChatApiTest.java`:

- `GET /csrf`, token og sessionscookie.
- WebSocket Upgrade på `/ws/chat` og tokenbekræftelse.
- Java-klientens oprettelse og efterfølgende tilslutning af rum.

Under `// Negative tests` testes forkert CSRF-token, oprettelse før tokenbekræftelse,
ugyldige rumnavne, ugyldige og ukendte rums-ID'er, ukendte operationer og dublerede
rumnavne. Ved dublerede navne simulerer database-mocken en unikhedsfejl.

Alle tre er integrationstests gennem den rigtige HTTPS/HTTP/1.1-server, ikke isolerede
unit-tests af én klasse. Testklassen viser kun testforløb og assertions.

Fælles opsætning ligger i `src/test/java/app/chat/support/`:

- `BaseApiTest` starter applikationen, opsætter RestAssured og database-mocken samt lukker testforbindelser.
- `TestWebSocket` håndterer certifikat, sessionscookie, WebSocket-forbindelse og tokenbekræftelse.

Testindstillinger ligger i `src/test/resources/application-test.yml`, som indlæses
af testprofilen i `BaseApiTest`.

PostgreSQL og en manuelt startet server er ikke nødvendige. Testene bruger
projektets lokale certifikat. Database-mocken nulstilles mellem tests;
disse tests kontrollerer ikke SQL, migrationer eller PostgreSQL.

## Postman

Hent først `GET https://localhost/csrf` med HTTP/1.1. Opret derefter en WebSocket-request
til `wss://localhost/ws/chat` med `Origin: https://localhost` og
`Cookie: JSESSIONID=<sessions-id fra Set-Cookie>`. Ved lokalt certifikat kan
certifikatkontrol slås fra i requestens indstillinger.
Send inden for 10 sekunder efter Connect:

```json
{"type":"authenticate","requestId":"1","payload":{"token":"<token fra /csrf>"}}
```

Efter svaret `authenticated` kan rummet oprettes og derefter tilsluttes:

```json
{"type":"createRoom","requestId":"2","payload":{"room_name":"Mit rum"}}
```

```json
{"type":"joinRoom","requestId":"3","payload":{"room_id":"<room_id fra roomCreated>"}}
```

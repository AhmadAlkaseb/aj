# WebSocket-chat

Et chatprogram, hvor flere terminalklienter kan oprette og tilslutte chatrum.
Beskeder sendes som JSON over en vedvarende WebSocket-forbindelse og gemmes i PostgreSQL.
Alle tilsluttede i samme rum modtager nye beskeder med det samme.

Klienten henter automatisk sessionscookie og CSRF-token, før chatten åbnes.
Serveren validerer beskederne og afviser blandt andet HTML-markup.

## Start serveren

Java 17, Maven og Docker skal være installeret. Kør fra projektmappen `websockets` i PowerShell:

```powershell
docker compose -f ../compose.yaml up -d postgres
mvn spring-boot:run
```

Behold terminalen åben. `Main` starter serveren på `https://localhost`
med WebSocket-adressen `wss://localhost/ws/chat`.
Porten er 443 og sættes i `Main.java`. Projektets lokale certifikat ligger i `certs/localhost.p12`.

## Start klienten

Åbn en anden terminal i samme projektmappe:

```powershell
mvn exec:java
```

1. Vælg **1** for at oprette et rum. Kopiér rummets ID.
2. Vælg derefter **2** for at tilslutte rummet med ID'et.
3. Indtast dit navn, og skriv beskeder.
4. Skriv `/exit` for at afslutte.

Start klienten i flere terminaler og brug samme rum-ID for at afprøve chatten.
Tidligere beskeder fra databasen bliver ikke hentet.

Hvis serverens port ændres, skal klientens adresse sættes med `CHAT_SERVER_URL`,
fx `$env:CHAT_SERVER_URL = "https://localhost:8443"`.

Maven er sat op til at starte `Client` automatisk. Klienten henter selv session og CSRF-token,
så denne fremgangsmåde kræver hverken kopiering af token eller hurtig indtastning.

## Valgfrit: Kald WebSocket direkte med wscat

Dette svarer til gRPC-projektets `grpcurl`-eksempel, men bruger
[wscat](https://github.com/websockets/wscat) til at sende JSON over WebSocket.
Start serveren først. Java-klienten behøver ikke at køre.
Brug PowerShell 7 samt Node.js og npm.

### Hent session, og åbn forbindelsen

Kopiér og kør hele blokken samlet. Den gemmer første WebSocket-besked i udklipsholderen:

```powershell
$session = Invoke-RestMethod https://localhost/csrf -SkipCertificateCheck -SessionVariable webSession
$cookie = $webSession.Cookies.GetCookies([uri]"https://localhost")["JSESSIONID"].Value

@{ type = "authenticate"; requestId = "1"; payload = @{ token = $session.token } } |
  ConvertTo-Json -Depth 3 -Compress | Set-Clipboard

npx --yes wscat `
  --connect wss://localhost/ws/chat `
  --origin https://localhost `
  --header "Cookie: JSESSIONID=$cookie" `
  --header "X-CSRF-TOKEN: $($session.token)" `
  --no-check
```

Når `Connected` vises, tryk **Ctrl+V og Enter inden for 10 sekunder**.
Det sender `authenticate` med tokenet. Vent på svaret `authenticated`.
Tokenet i headeren alene er ikke nok; serveren kræver denne første besked.

`--connect` vælger WebSocket-adressen, `--origin` sender den tilladte origin,
og `--header` sender sessionscookie og token.
`--no-check` og `-SkipCertificateCheck` accepterer det lokale certifikat i denne demo.
En backtick i slutningen af linjen fortsætter kommandoen på næste linje.

### Opret et rum

Skriv følgende direkte ved wscat-prompten, og tryk Enter:

```json
{"type":"createRoom","requestId":"2","payload":{"room_name":"Mit terminalrum"}}
```

Kopiér `payload.room_id` fra svaret `roomCreated`. Rumnavnet skal være unikt.

### Tilslut rummet, og send beskeder

Erstat `RUM-ID` med det returnerede ID. Skriv én JSON-besked pr. linje:

```json
{"type":"joinRoom","requestId":"3","payload":{"room_id":"RUM-ID"}}
{"type":"chat","requestId":"4","payload":{"room_id":"RUM-ID","sender":"Anna","content":"Hej fra terminalen!"}}
```

`type` vælger handlingen, `requestId` kobler svaret til forespørgslen,
og `payload` indeholder data. I wscat skriver du JSON direkte uden PowerShell-anførselstegn.

For at chatte med flere deltagere: Åbn en ny terminal, gentag session- og forbindelsesblokken,
bekræft tokenet og tilslut det samme rum-ID. Afslut wscat med **Ctrl+C**.

## Kør tests

Start først PostgreSQL og serveren med kommandoerne ovenfor.
Kør derefter i en anden terminal:

```powershell
mvn test
```

I `ChatApiTest.java` viser hvert kald endpoint, operation, JSON-data og forventet svar:
`callEndpoint("/ws/chat", "createRoom", ...)`.
Testene kontrollerer kun WebSocket-operationerne. WebSocket åbnes med GET Upgrade, og operationerne
`createRoom`, `joinRoom` og `chat` sendes derefter som JSON-feltet `type`.
`WebSocketTestClient.java` samler klientforbindelsen og beskedudvekslingen.
Session og CSRF-token hentes automatisk som nødvendig forbindelsesopsætning, ikke som separate tests.
Der bruges ingen BaseApiTest, testserver eller database-mocks.
Hvis Main ikke kører, fejler testene.

Testene opretter unikke rum og beskeder i den rigtige database og sletter dem ikke bagefter.
Kun testens egne klientforbindelser lukkes. En anden serveradresse kan sættes med `CHAT_SERVER_URL`.

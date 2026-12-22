# gRPC-chat

Chatten kan bruges gennem den interaktive Java-klient eller ved at kalde gRPC-endpoints direkte med `grpcurl`. Begge sender beskeder som binær Protobuf over HTTP/2. Når du bruger `grpcurl`, skriver og læser du JSON i terminalen; værktøjet konverterer mellem JSON og Protobuf ud fra `.proto`-filerne.

## Start serveren

Kør kommandoerne fra projektmappen i PowerShell. Java 17 og Maven skal være installeret, og PostgreSQL skal være startet med projektets tabeller. Databaseforbindelsen konfigureres i `DatabaseConfig` via `DB_URL`, `DB_USER` og `DB_PASSWORD`.

```powershell
mvn compile exec:java
```

`Main` starter applikationen gennem `ServerApplication`. Der startes to servere på denne computer:

- HTTP på `127.0.0.1:8082` udsteder session og CSRF-token.
- gRPC på `127.0.0.1:50051` håndterer oprettelse af rum og chatbeskeder.

Portene kan ændres med miljøvariablerne `HTTP_PORT` og `GRPC_PORT`. Eksemplerne nedenfor bruger standardportene.

## Brug den interaktive Java-klient

Åbn en anden terminal, og kør:

```powershell
mvn exec:java "-Dexec.mainClass=Client"
```

1. Vælg at oprette et rum eller tilslutte et eksisterende med dets ID.
2. Indtast dit navn.
3. Skriv din første besked for at tilslutte rummet. Derefter kan du sende og modtage beskeder løbende.
4. Skriv `/exit` for at afslutte.

`SessionClient` henter automatisk session og CSRF-token. `ChatClient` sender dem som metadata ved gRPC-kaldene. Når du afslutter med `/exit`, lukkes chatstreamen, sessionen og gRPC-forbindelsen.

For at prøve med flere deltagere starter du klienten i flere terminaler og bruger samme rum-ID. Nye deltagere modtager beskeder fra det tidspunkt, hvor deres første gyldige besked er sendt; tidligere beskeder bliver ikke hentet.

## Kald endpoints direkte med grpcurl

`grpcurl` skal være installeret og på PATH. Java-klienten behøver ikke at køre. Behold serverterminalen åben, og kør følgende i en anden terminal.

### Hent session og CSRF-token

```powershell
$session = Invoke-RestMethod http://127.0.0.1:8082/csrf -SessionVariable webSession
```

Dette opretter en anonym session. `$session` indeholder sessionens ID og token, mens `$webSession` gemmer HTTP-cookien til senere lukning af sessionen. Serverens gRPC-interceptor kontrollerer, at ID og token passer sammen. Hent en ny session i hver terminal og efter en genstart af serveren.

### Opret et rum

```powershell
'{"roomName":"Mit chatrum"}' | grpcurl -plaintext `
  -import-path src/main/java `
  -proto p4_grpc/chat.proto `
  -H "x-session-id: $($session.sessionId)" `
  -H "x-csrf-token: $($session.token)" `
  -d '@' `
  127.0.0.1:50051 chat.ChatService/CreateRoom
```

`CreateRoom` modtager én request og returnerer ét svar med blandt andet `roomId`. Kopiér ID'et til chatbeskederne nedenfor. Rumnavnet skal være unikt; et eksisterende navn giver `AlreadyExists`.

Kommandoens dele forklares her én gang; de fælles flag gælder også for `Chat`:

| Del | Forklaring |
| --- | --- |
| `'{"roomName":"Mit chatrum"}'` | Requestens JSON-body. PowerShells enkeltanførselstegn bevarer JSON'ens dobbelte anførselstegn. |
| `\|` | Sender JSON-teksten til `grpcurl` gennem standardinput (stdin). |
| `grpcurl` | Kalder gRPC-endpointet, omsætter JSON til binær Protobuf og viser svaret som JSON. |
| `-plaintext` | Bruger en forbindelse uden TLS, som den lokale server er sat op til. |
| `-import-path src/main/java` | Rodmappen, hvor værktøjet leder efter protofiler, inklusive importerede filer. |
| `-proto p4_grpc/chat.proto` | Servicebeskrivelsen relativt til importmappen. Den definerer RPC-metoderne og importerer beskedtyperne fra `p1_persistence/model/chat_messages.proto`. Det gør server reflection unødvendig. |
| `-H "x-session-id: $($session.sessionId)"` | Sender sessionens ID som gRPC-metadata. PowerShell indsætter værdien fra `$session` med udtrykket `$(...)`. |
| `-H "x-csrf-token: $($session.token)"` | Sender sessionens tilhørende CSRF-token som endnu et metadatafelt. |
| `-d '@'` | Læser requestdata fra stdin. Anførselstegnene sikrer, at PowerShell sender `@` som tekst til værktøjet. |
| `127.0.0.1:50051` | Serverens adresse og gRPC-port. |
| `chat.ChatService/CreateRoom` | Endpointets proto-pakke (`chat`), service (`ChatService`) og RPC-metode (`CreateRoom`). gRPC-kald angives med RPC-navne frem for REST-metoder som `GET`. |

PowerShells backtick (`` ` ``) i slutningen af en linje fortsætter kommandoen på næste linje. Den skal stå allersidst uden efterfølgende mellemrum.

### Tilslut et rum, og hold chatten åben

```powershell
grpcurl -plaintext `
  -import-path src/main/java `
  -proto p4_grpc/chat.proto `
  -H "x-session-id: $($session.sessionId)" `
  -H "x-csrf-token: $($session.token)" `
  -d '@' `
  127.0.0.1:50051 chat.ChatService/Chat
```

`Chat` åbner en tovejsstream, så både klient og server kan sende flere beskeder over samme kald. Her er ingen pipe med en færdig body, så `-d '@'` læser i stedet det, du skriver direkte i terminalen.

Erstat `RUM-ID` med ID'et fra oprettelsen. Skriv én JSON-besked pr. linje, og tryk Enter. Brug ingen ydre enkeltanførselstegn eller PowerShell-pipe:

```json
{"roomId":"RUM-ID","sender":"Anna","content":"Hej!"}
{"roomId":"RUM-ID","sender":"Anna","content":"Er der nogen her?"}
```

Den første gyldige besked tilslutter dig rummet, gemmes i databasen og sendes til alle tilsluttede, inklusive dig selv. Der findes ikke et separat `Join`-endpoint. Brug samme rum-ID i alle beskeder på denne stream.

For at tilslutte en anden deltager åbner du en ny terminal, henter en ny session og åbner `Chat` igen. Send en besked med samme rum-ID og et andet afsendernavn. Deltageren modtager først rummets beskeder efter sin første gyldige besked; tidligere beskeder bliver ikke hentet.

Tryk `Ctrl+C` for at lukke forbindelsen og forlade rummet.

### Luk sessionen efter chatten

```powershell
Invoke-RestMethod -Method Delete `
  -Uri http://127.0.0.1:8082/csrf `
  -WebSession $webSession `
  -Headers @{ 'X-CSRF-TOKEN' = $session.token }
```

HTTP-kaldet bruger sessionens cookie og token til at lukke sessionen. Derefter kan den ikke længere bruges til gRPC-kald.

## Kør endpointtestene

Med serveren startet og `grpcurl` på PATH:

```powershell
mvn test "-Dtest=ChatEndpointIT"
```

`ChatEndpointIT` indeholder testene. `GrpcTestClient` er hjælpeklassen, som kalder endpoints via `grpcurl` og kontrollerer gRPC-status og JSON-svar. REST Assured bruges til HTTP-endpointet `/csrf`. Chat-testen kontrollerer én besked og dens svar, ikke en vedvarende samtale mellem flere deltagere.

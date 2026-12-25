# SSE – chatrum i terminalen

Programmet læser chatrum fra gRPC-projektets PostgreSQL-database med Server-Sent Events.
Klienten får alle eksisterende rum én gang ved tilslutning.
Derefter sendes kun nyoprettede rum, én gang til hver tilsluttet klient.
Serveren kontrollerer databasen hvert andet sekund.
Klienten holder forbindelsen åben og udskriver nye events som JSON. Der er ingen hjemmeside.

## Start serveren

Du skal bruge Java 17, Maven og Docker. Kør fra projektmappen:

```powershell
docker compose -f ../compose.yaml up -d postgres
mvn spring-boot:run
```

Serveren kører på `http://localhost:8081`. Porten sættes i `Main.java`.
Databasen er som standard `grpc_chat`; forbindelsen kan ændres med `DB_URL`, `DB_USER` og `DB_PASSWORD`.

## Start terminalklienten

Åbn en anden terminal i samme mappe:

```powershell
mvn exec:java
```

Klienten henter automatisk session og CSRF-token, opretter et abonnement og lytter efter data.
Afslut med **Ctrl+C**. Ved afbrydelse forsøger klienten at forbinde igen efter to sekunder.
Forbindelsen holdes åben, indtil klienten eller serveren lukker den.
Ved genforbindelse sendes en frisk startliste. Keep-alive-kommentarer holder forbindelsen aktiv
uden at gentage listen i terminalen.
Ændringer og sletninger af eksisterende rum udsendes ikke; strømmen viser nye rum.

Start gRPC-projektet og opret et rum dér for at se listen ændre sig.
Eksisterende rum vises også. SSE-klienten kan kun modtage data, ikke oprette eller ændre rum.
En anden serveradresse kan sættes med `SSE_SERVER_URL`.

## Direkte kald fra PowerShell

Serveren skal køre. Disse tre trin svarer til terminalklientens forløb:

```powershell
$baseUrl = "http://localhost:8081"
$csrf = Invoke-RestMethod "$baseUrl/csrf" -SessionVariable session

$headers = @{ $csrf.headerName = $csrf.token }
$subscription = Invoke-RestMethod "$baseUrl/api/rooms/subscriptions" -Method Post -WebSession $session -Headers $headers

$cookie = $session.Cookies.GetCookieHeader([uri]$baseUrl)
curl.exe -N -H "Cookie: $cookie" -H "Accept: text/event-stream" "$baseUrl/api/rooms/events?subscriptionId=$($subscription.subscriptionId)"
```

`-N` får curl til at vise events løbende. Afslut med **Ctrl+C**.

## Sikkerhed

- **CSRF:** POST opretter et abonnement i HTTP-sessionen og kræver et matchende CSRF-token.
  Forkert eller manglende token/cookie giver HTTP 403.
- **Session:** SSE-kaldet kræver både sessionscookie og et abonnement, som tilhører sessionen.
  Abonnementer er anonyme og giver ikke brugerautentificering.
- **XSS:** HTTP-svar får Content-Security-Policy og nosniff. Terminalklienten udskriver JSON
  som tekst og fortolker ikke rumnavne som HTML.
- **Database:** Programmet bruger en fast SELECT og read-only databaseforbindelser.

## Test

Start PostgreSQL og Main først, og kør:

```powershell
mvn test
```

`RoomApiTest` har én positiv test af GET /api/rooms/events og den første rooms-event og én
negativ test af ukendte og andre sessioners abonnementer. Der er ingen selvstændige CSRF-tests; session og token hentes kun som
nødvendig opsætning. Testene starter ingen server og ændrer ikke databasen.
Kald og assertions bruger REST Assured. `FirstSseEventFilter` læser den første data-event
og lukker testforbindelsen, så testen ikke venter på, at den vedvarende SSE-strøm slutter.

## Struktur

`p1_persistence/model` → `p2_dao` → `p3_controller` → `p4_sse`.
`p5_security` samler CSRF og XSS, og `p6_client` indeholder terminalklientens forbindelse.

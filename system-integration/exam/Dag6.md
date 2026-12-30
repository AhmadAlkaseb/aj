# Dag 6 – korte eksamenssvar

Udvalgte spørgsmål: **praktik 28**, samt **teori 38, 32, 33, 34 og 35**. Kodeeksemplerne er uddrag fra projekterne; illustrative eksempler er markeret.

## Praktik 28 – Explain the SSE implementation and compare its capabilities with gRPC and WebSockets

SSE sender løbende events fra server til klient over én åben HTTP-forbindelse. Projektet læser chatrum fra gRPC-projektets database og sender dem som JSON i en `text/event-stream`.

Klienten henter først `/csrf` med en sessionscookie og opretter derefter et abonnement med `POST /api/rooms/subscriptions`. POST kræver sessionens CSRF-token. Den åbner derefter strømmen med abonnementets ID og samme cookie.

Kilde: [RoomController.java](server-sent-events/src/main/java/p3_controller/RoomController.java), linje 29–53.

```java
@GetMapping(value = "/api/rooms/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public SseEmitter subscribe(@RequestParam String subscriptionId, HttpServletRequest request) throws IOException {
    var session = request.getSession(false);
    if (session == null || !subscriptionId.equals(session.getAttribute(SUBSCRIPTION))) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    return events.subscribe();
}
```

Et abonnement fra en anden session giver `403`. Abonnementet er anonymt og er ikke brugerautentifikation.

Kilde: [RoomEvents.java](server-sent-events/src/main/java/p4_sse/RoomEvents.java), linje 33–50 og 55–75.

```java
var emitter = new SseEmitter(0L);
// ... registrér klient og callbacks til oprydning ...
emitter.send(SseEmitter.event().name("rooms").reconnectTime(2000).data(rooms));
```

`0L` fjerner emitterens timeout. Først sendes alle eksisterende rum; derefter læser `publish()` databasen med en konfigurerbar pause på som standard to sekunder:

```java
@Scheduled(fixedDelayString = "${dashboard.poll-interval-ms:2000}")
public synchronized void publish() {
    // ... hent rum og gennemløb klienterne ...
    var newRooms = rooms.stream()
            .filter(room -> !entry.getValue().contains(room.id())).toList();
    if (!newRooms.isEmpty()) {
        client.send(SseEmitter.event().name("rooms").data(newRooms));
        newRooms.forEach(room -> entry.getValue().add(room.id()));
    }
    // ... heartbeat og fejlhåndtering ...
}
```

Uddraget viser de centrale linjer fra metoden. Serveren husker sete rum-ID'er pr. forbindelse, sender keep-alive-kommentarer ved inaktivitet og fjerner lukkede forbindelser. Integrationen er databasebaseret: SSE kalder ikke gRPC, men læser samme `chat_rooms`-tabel via [ChatRoomRepository.java](server-sent-events/src/main/java/p2_dao/ChatRoomRepository.java), metoden `findAll`.

| Egenskab | SSE | WebSockets | gRPC |
| --- | --- | --- | --- |
| Retning | Server → klient | Begge retninger | Unary samt server-, klient- og bidirektionel streaming |
| Format | UTF-8-tekst; her JSON i events | Tekst eller binære beskeder; her JSON | Typisk binær Protobuf med `.proto`-kontrakt |
| Browser | Indbygget `EventSource` | Indbygget `WebSocket` | Kræver typisk gRPC-Web eller en gateway med streamingbegrænsninger |
| Genforbindelse | Automatisk med `EventSource` | Skal håndteres af klienten | Afhænger af klient og konfiguration; streams genoptages ikke automatisk |
| Typisk brug | Notifikationer og dashboards | Chat og interaktiv kommunikation | Typede servicekald og streaming mellem systemer |

Projektets gRPC-kontrakt har unary `CreateRoom` og bidirektionel `Chat` i [chat.proto](gRPC/src/main/java/p4_grpc/chat.proto). WebSocket-projektet håndterer klientbeskeder i [ChatHandler.java](websockets/src/main/java/p4_websocket/ChatHandler.java). SSE-klienten kan kun modtage rum; skrivning kræver et separat request eller en anden API.

SSE-implementeringen udsender hverken ændringer eller sletninger af eksisterende rum. Ved genforbindelse sendes en ny startliste. Den har ingen event-ID'er eller historik til genafspilning, så den garanterer ikke exactly-once-levering. Klienttilstanden ligger i serverens hukommelse, og databasepolling samt åbne forbindelser giver en skaleringsomkostning.

## Teori 38 – Explain what does SSE consist of, its use cases, and the EventSource JavaScript interface

SSE består af et HTTP GET-request, et svar med `Content-Type: text/event-stream` og en forbindelse, som holdes åben. Serveren sender UTF-8-tekst opdelt i events med en tom linje imellem. Det passer til fx dashboards, notifikationer og status på baggrundsjob. Se [MDN: Using server-sent events](https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events/Using_server-sent_events).

```text
event: rooms
retry: 2000
data: [{"id":"<rum-id>","name":"Eksamen","createdAt":"2026-12-30T10:00:00Z"}]

```

Illustrativt event: `event` angiver navnet, `data` er indholdet, og `retry` angiver genforbindelsesintervallet i millisekunder. Et valgfrit `id` kan bruges med `Last-Event-ID`, hvis serveren understøtter genafspilning. En linje med `:` er en kommentar, fx heartbeat.

Illustrativ browserklient efter oprettelse af projektets abonnement:

```javascript
const source = new EventSource(
  `/api/rooms/events?subscriptionId=${encodeURIComponent(subscriptionId)}`
);
source.addEventListener("rooms", event => {
  const rooms = JSON.parse(event.data);
  console.log(rooms);
});
source.onerror = () => console.log("Forbindelsen blev afbrudt");
// Kald source.close(), når abonnementet skal afsluttes.
```

`EventSource` parser strømmen og genforbinder normalt automatisk. Navngivne events kræver `addEventListener`; `onmessage` bruges til events uden et specifikt navn. Native `EventSource` kan ikke sætte en vilkårlig `Authorization`-header; projektets sessionscookie sendes automatisk ved same-origin-kald.

Projektet bruger faktisk en Java-terminalklient, ikke JavaScript: [SseClient.java](server-sent-events/src/main/java/p6_client/SseClient.java), metoderne `listen`, `readStream` og `readEvent`. Den parser selv events og forsøger genforbindelse efter to sekunder.

## Teori 32 – Explain JWT-based authentication. What does a JWT consist of? What is a claim? How can a JWT be revoked?

Ved JWT-baseret autentifikation modtager klienten et token efter login og sender det til API'et, typisk som `Authorization: Bearer <JWT>`. API'et validerer tokenet, før oplysningerne bruges til adgangskontrol.

Et almindeligt signeret JWT har tre Base64URL-kodede dele:

```text
header.payload.signature
```

Headeren beskriver bl.a. algoritmen; payload indeholder claims; signaturen beskytter integritet og bekræfter udstederen. Payload er ikke krypteret og må derfor ikke indeholde hemmeligheder. JWT kan også krypteres som JWE; tredelingen beskriver den signerede JWS-form, som projektet bruger. Se [RFC 7519](https://www.rfc-editor.org/rfc/rfc7519).

En **claim** er en oplysning i tokenet:

| Claim | Betydning |
| --- | --- |
| `sub` | Hvem tokenet vedrører, fx bruger-ID |
| `iss` | Udsteder |
| `aud` | Tiltænkt modtager |
| `exp` | Udløbstid |
| `jti` | Tokenets unikke ID |

I [AccessTokenValidator.java](restful/src/main/java/p5_security/authentication/jwt/AccessTokenValidator.java), linje 28–47 og 51–76, kontrollerer Nimbus signaturen med Keycloaks offentlige nøgler, tillader kun `RS256` og validerer issuer, audience og udløbstid. Koden kræver desuden bl.a. `sub` og `jti` og afviser tilbagekaldte tokens. At afkode tokenet er ikke det samme som at validere det.

Et JWT kan ikke ændres efter udstedelse uden at ødelægge signaturen. Revocation kræver derfor fx en denylist over `jti`, en serverkontrolleret tokenversion eller kontrol via en central tjeneste. Kort levetid begrænser skaden, men er ikke øjeblikkelig revocation. Tilbagekaldelse af et refresh-token stopper nye access-tokens; allerede udstedte access-tokens kan stadig virke indtil udløb.

Projektets denylist ligger i Redis med TTL indtil tokenets udløb:

```java
redis.setex("revoked:" + tokenId, secondsLeft, "true");
```

Kilde: [TokenRevocationStore.java](restful/src/main/java/p5_security/authentication/redis/TokenRevocationStore.java), linje 15–39. Det giver hurtig tilbagekaldelse ved logout, men kræver et Redis-opslag ved validering. Hvis Redis er utilgængelig, afvises adgang med `503`. At slette klientens lokale token tilbagekalder ikke en stjålet kopi.

## Teori 33 – Explain OAuth2/OIDC, including the differences between resource owner, resource server, authorization server, and client

**OAuth2** er en ramme til autorisation: en klient får begrænset adgang til en beskyttet ressource via et access-token. **OIDC** tilføjer autentifikation oven på OAuth2 med bl.a. et ID-token, der fortæller klienten om den indloggede bruger. Se [OpenID Connect Core](https://openid.net/specs/openid-connect-core-1_0.html).

| Rolle | Ansvar | Eksempel i REST-projektet |
| --- | --- | --- |
| Resource owner | Har rettighed til at give adgang | Brugeren |
| Client | Anmoder om og bruger adgang | Loginapplikationen med backendens kodeudveksling |
| Authorization server | Logger brugeren ind og udsteder tokens | Keycloak |
| Resource server | Beskytter data og validerer access-token | REST-API'et med bøger |

Projektets backend udfører både klientopgaver i login-flowet og resource-server-opgaver ved API-kald.

Authorization Code-flow med PKCE:

1. Klienten starter login med `state` og en PKCE-challenge.
2. Brugeren logger ind hos authorization serveren.
3. Browseren sendes tilbage med en kortlivet autorisationskode og `state`.
4. Klienten kontrollerer `state` og udveksler koden med den oprindelige PKCE-verifier.
5. Klienten bruger access-tokenet til at kalde resource serveren.

Kilde: [KeycloakOAuthService.java](restful/src/main/java/p5_security/authentication/oauth/KeycloakOAuthService.java), metoderne `startLogin` og `exchangeCode`.

```java
+ "&response_type=code&scope=openid&state=" + encode(state)
+ "&code_challenge=" + encode(challenge) + "&code_challenge_method=S256";
```

Uddraget er slutningen af login-URL'en. `scope=openid` anmoder om OIDC. `state` binder svaret til loginforsøget, og PKCE binder kodeudvekslingen til den oprindelige verifier. REST-API'et bruger access-tokenet til API-adgang; et ID-token må ikke bruges som erstatning. OAuth2 kræver ikke, at access-tokens er JWT'er.

## Teori 34 – Compare cookie-based authentication, JWT-based authentication, and OAuth2/OIDC-based authentication. Focus on pros and cons, and when to use each one

Begreberne beskriver forskellige ting: cookies er en browsermekanisme til lagring og transport, JWT er et tokenformat, og OAuth2/OIDC er protokoller til autorisation og login. De kan kombineres.

| Løsning | Fordele | Ulemper | Typisk brug |
| --- | --- | --- | --- |
| Sessionscookie med serverlagret session | Enkel browserintegration og central logout | Kræver sessionslager; automatisk medsendte cookies giver CSRF-risiko | Webapp og backend under samme kontrol |
| Signeret JWT som bearer-token | Kan valideres lokalt og bruges af flere API'er | Stjålne tokens kan genbruges; øjeblikkelig revocation kræver ekstra tilstand | API-klienter, mobilapps og flere tjenester |
| OAuth2/OIDC | Central loginudbyder, SSO og delegeret adgang | Flere komponenter og et mere komplekst redirect-/tokenflow | Login via identitetsudbyder og adgang på tværs af systemer |

Sessionscookies bør sikres med HTTPS, `Secure`, `HttpOnly`, passende `SameSite`, sessionsrotation og CSRF-beskyttelse. Et JWT kan også ligge i en cookie og får da tilsvarende CSRF-hensyn. Tokens i `localStorage` kan læses ved XSS; lagring i hukommelsen begrænser persistens, men fjerner ikke XSS-risikoen. En backend-for-frontend kan holde OAuth-tokens på serveren og kun udstede en sessionscookie til browseren.

I projektet kombinerer `restful` Keycloak OAuth2/OIDC med JWT-access-tokens og Redis-revocation. `graphql` bruger derimod egne opaque bearer-tokens, ikke JWT'er, mens sessionscookien bruges separat til CSRF. SSE bruger anonyme sessioner og abonnementer; det er ikke brugerlogin.

## Teori 35 – Explain how SOP, CORS, and preflight requests work

**SOP (Same-Origin Policy)** begrænser en browsers JavaScript i at læse data fra en anden origin. En origin består af **protokol, hostname og port**. Derfor er `http://localhost:3000` og `http://localhost:7070` forskellige origins.

**CORS** er serverens måde at tillade browseren at læse bestemte cross-origin-svar. Browseren håndhæver reglerne; CORS er hverken brugerautentifikation eller beskyttelse mod direkte kald fra fx curl. Se [MDN: CORS](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CORS).

Ved et cross-origin-kald, der fx bruger `Authorization` eller `Content-Type: application/json`, sender browseren normalt først en **preflight**:

```http
OPTIONS /api/v1/books
Origin: https://app.example
Access-Control-Request-Method: POST
Access-Control-Request-Headers: authorization, content-type
```

Illustrativt tilladende svar:

```http
HTTP/1.1 204 No Content
Access-Control-Allow-Origin: https://app.example
Access-Control-Allow-Methods: POST
Access-Control-Allow-Headers: authorization, content-type
Vary: Origin
```

Browseren sender derefter det egentlige request, hvis kontrollen lykkes. Det egentlige svar skal også have de relevante CORS-headers. Simple requests kan sendes uden preflight; browseren kan stadig blokere JavaScripts adgang til svaret.

Ved cross-origin-kald med cookies kræves normalt `credentials: "include"`, en konkret tilladt origin og `Access-Control-Allow-Credentials: true`; `*` kan ikke bruges som tilladt origin i den situation. Cookiepolitikker og `SameSite` gælder stadig.

CORS forhindrer ikke generelt CSRF, fordi visse requests kan sendes uden adgang til svaret. Projektets [CsrfProtection.java](restful/src/main/java/p5_security/csrf/CsrfProtection.java), metoden `register`, kontrollerer derfor også `Origin` og `Sec-Fetch-Site` på følsomme kald. Det er en serverkontrol, ikke en CORS-konfiguration; en fremmed frontend bliver ikke tilladt alene ved at tilføje CORS-headers.

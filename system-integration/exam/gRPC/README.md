# gRPC-chat

En lille Java 17/Maven-chat med en unary RPC til at oprette chatrum og en bidirectional streaming RPC til chatbeskeder. Beskeder gemmes i PostgreSQL, som kan administreres med pgAdmin.

## Klassernes rækkefølge

### P1 — gRPC-kontrakt og Protobuf

- Mappe: `src/main/java/app/grpc/chat/p1_proto/`

- `chat.proto` beskriver RPC-metoderne og deres beskedtyper.
- Maven genererer Java-klasserne automatisk under `target/`; de skal ikke redigeres manuelt.

### P2 — Databaseopsætning

- `docker-compose.yml` starter PostgreSQL og pgAdmin.
- `src/main/resources/db/init.sql` opretter tabeller og indeks.
- Mappe: `src/main/java/app/grpc/chat/p2_database/`
- `DatabaseConfig` åbner forbindelser til PostgreSQL.

### P3 — Datamodeller

- Mappe: `src/main/java/app/grpc/chat/p3_models/`
- `ChatRoom` repræsenterer et chatrum.
- `ChatMessage` repræsenterer en gemt besked.

### P4 — Databaseadgang

- Mappe: `src/main/java/app/grpc/chat/p4_repositories/`
- `ChatRoomRepository` opretter og finder chatrum.
- `MessageRepository` gemmer beskeder.

### P5 — Validering og chatlogik

- Mappe: `src/main/java/app/grpc/chat/p5_business/`
- `MessageValidator` validerer rum-, afsender- og beskedtekst.
- `ChatService` håndterer oprettelse af rum og afsendelse af beskeder.

### P6 — gRPC-tjenester

- Mappe: `src/main/java/app/grpc/chat/p6_grpc/`
- `ChatGrpcService` implementerer unary-kaldet og streaming-chatten. Beskeder bliver sendt til alle aktive forbindelser i samme chatrum.

### P7 — Programopstart

- `src/main/java/ChatServer.java` starter gRPC-serveren.
- `src/main/java/Client.java` lader brugeren oprette et rum via unary RPC eller tilslutte et eksisterende rum og chatte via streaming RPC.
- `src/main/java/app/grpc/chat/p7_client/ChatClient.java` samler klientens gRPC-kald, så de kan testes separat.
- `src/test/java/app/grpc/chat/p7_client/ChatClientTest.java` tester klientens unary- og streamingkald med Given/When/Then, inklusive fejlscenarier.

## Kør projektet

Start databasen og pgAdmin:

```powershell
docker compose up -d
```

Byg projektet og kør testene:

```powershell
mvn test
```

Klienttestene bruger en lokal gRPC-testserver og kræver ikke Docker eller PostgreSQL.

Start først gRPC-serveren i én terminal:

```powershell
mvn compile exec:java
```

Start derefter klienten i en anden terminal:

```powershell
mvn compile exec:java "-Dexec.mainClass=Client"
```

Klienten viser en menu, hvor du kan oprette et nyt rum eller indtaste et eksisterende rums ID. Del rums-ID'et med en anden klient. Begge brugere skal sende deres første besked for at blive tilsluttet; derefter vises nye beskeder løbende, mens klienten bliver åben. Skriv `/exit` for at forlade chatten. Chatten viser nye beskeder, ikke tidligere beskeder fra databasen.

Serveren lytter som standard på port `50051`. pgAdmin åbnes på `http://localhost:5050`.

pgAdmin-forbindelsen til databasen bruger host `postgres`, port `5432`, database `grpc_chat` og som standard `chat_user`/`local_dev_password`. Log ind i pgAdmin med `admin@example.com`/`local_pgadmin_password`.

Indstillingerne kan overskrives med miljøvariablerne `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `PGADMIN_EMAIL`, `PGADMIN_PASSWORD`, `DB_URL`, `DB_USER`, `DB_PASSWORD` og `GRPC_PORT`. Standardadgangskoderne er kun til lokal udvikling.

## Sikkerhed

- **SQL-injection:** Repository-klasserne bruger `PreparedStatement` og parameterbinding.
- **XSS:** Den browserbaserede sikkerhedsdemonstration viser beskeder med `textContent` i `src/main/resources/templates/index.html`, så beskedindhold behandles som tekst og ikke HTML.
- **CSRF:** `src/main/java/app/grpc/chat/p8_web/SecurityConfig.java` holder Spring Security's CSRF-beskyttelse aktiv. POST-kald til `/api/messages` kræver et gyldigt CSRF-token; testen verificerer, at et kald uden token afvises.
- Webdemonstrationen er adskilt fra gRPC-chatten og gemmer kun beskeder i hukommelsen. Den er til undervisning og er ikke en autentificeret produktionschat.

Start webdemonstrationen i en terminal:

```powershell
mvn compile exec:java "-Dexec.mainClass=app.grpc.chat.p8_web.SecurityDemoWebApplication"
```

Åbn derefter `http://localhost:8080`. gRPC-serveren og terminalklienten startes som før.

## VS Code

Åbn projektmappen i VS Code, og installér udvidelsespakken **Extension Pack for Java**. Maven-projektet kan derefter bygges fra terminalen eller Maven-panelet.

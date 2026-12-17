# SSE – live-dashboard over chatrum

Java 17 / Spring Boot-dashboard til gRPC-chatten. gRPC opretter rum i PostgreSQL;
dashboardet læser samme database og sender listen til browseren med Server-Sent Events.
Der skal ikke ændres noget i gRPC-projektet.

## Start

Du skal bruge Java 17+, Maven og Docker Desktop.

Start den fælles opsætning fra `exam/compose.yaml`. gRPC og SSE deler
`grpc_chat`-databasen og viser derfor de samme rum.

```powershell
docker compose -f ../compose.yaml up -d
mvn spring-boot:run
```

Åbn **http://localhost:8081**. gRPC-webdemoens port 8080 er dermed ledig.

Start gRPC-server og klient fra gRPC-mappen i separate terminaler:

```powershell
mvn compile exec:java
```

```powershell
mvn compile exec:java "-Dexec.mainClass=Client"
```

Opret et rum i klienten. Det dukker normalt op på dashboardet inden for ca. to sekunder.
Eksisterende rum vises også, når siden åbnes. Flere browserfaner kan følge samme oversigt.

## PostgreSQL og pgAdmin

- PostgreSQL: `localhost:5432`, database `grpc_chat`, bruger `chat_user`, kode `local_dev_password`.
- pgAdmin: http://localhost:5050, login `admin@example.com` / `local_pgadmin_password`.
- Registrér server i pgAdmin med host `postgres`, port `5432` og databaseoplysningerne ovenfor.
- `../compose.yaml` (fælles databaseinitialisering) er kompatibel med gRPC-projektets skema og kører ved første initialisering af en tom databasevolume.
- Adgangskoderne er kun til lokal demonstration. Stop med `docker compose -f ../compose.yaml stop`; undgå `down -v`, som sletter databasedata.

Miljøvariabler: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT` til Java.
Compose understøtter `PGADMIN_EMAIL` og `PGADMIN_PASSWORD`. Databasebrugere og databaser defineres i den fælles fils initialiserings-SQL.

## Sådan virker SSE

1. Browserens `EventSource` åbner `GET /api/rooms/events`.
2. Serveren sender straks en `rooms`-event med alle eksisterende rum som JSON.
3. En fælles scheduler læser databasen hvert andet sekund, når der er tilsluttede browsere.
4. Hver browser får en ny samlet liste og viser navn, tidspunkt og ID.
5. Browseren genforbinder automatisk ved afbrydelse og får en frisk liste. Serveren lukker
   forbindelser efter fem minutter, hvorefter browseren også genforbinder.

Serveren poller databasen; browseren poller ikke serveren. SSE er envejs fra server til browser.
De regelmæssige events holder forbindelsen aktiv. Den samlede liste gør løsningen enkel og
tåler genforbindelse uden eventhistorik eller tidsstempel-cursor. Dette er til en lille eksamensdemo;
store datamængder ville kræve en anden strategi. Der er intet login eller private rum.

## Mappernes rækkefølge

Java-koden er opdelt i nummererede pakker under `src/main/java/app/sse/`,
så projektet kan gennemgås i denne rækkefølge til eksamen:

```text
app/sse/
├── p1_models/
│   └── ChatRoom.java
├── p2_repositories/
│   └── ChatRoomRepository.java
├── p3_business/
│   └── RoomEvents.java
├── p4_web/
│   └── RoomController.java
├── p5_security/
│   └── SecurityConfig.java
└── p6_startup/
    └── DashboardApplication.java
```

| Mappe | Hvad sker der her? |
|---|---|
| `p1_models` | Beskriver et chatrum med ID, navn og tidspunkt |
| `p2_repositories` | Læser chatrum fra PostgreSQL med JDBC |
| `p3_business` | Holder styr på SSE-forbindelser, læser databasen løbende og udsender listen |
| `p4_web` | Modtager browserens GET-kald og åbner SSE-strømmen |
| `p5_security` | Konfigurerer HTTP-adgang, CSRF og sikkerhedsheadere |
| `p6_startup` | Starter Spring Boot og scheduling; scanner alle pakker under `app.sse` |

Testen ligger tilsvarende i `src/test/java/app/sse/p4_web/DashboardTest.java`.
Numrene angiver forklaringsrækkefølgen; programmet starter i `p6_startup`.

Ressourcerne følger Springs standardplaceringer under `src/main/resources/`:
`../compose.yaml` indeholder databaseskemaet, `static/` indeholder HTML, CSS og JavaScript,
og `application.properties` indeholder database- og serverindstillinger.

## Sikkerhed

- **SQL-injection:** Dashboardet bruger en fast SELECT uden brugerinput. Der er ingen
  søgeparametre eller dynamisk SQL. Hvis filtrering tilføjes, skal værdier bindes som
  JDBC-parametre med `?`. gRPC-projektets eksisterende INSERT bruger `PreparedStatement`.
- **Database:** Dashboardets forbindelser sættes til read-only på sessionsniveau.
  Det er ekstra beskyttelse, ikke en erstatning for en separat databasebruger med SELECT-rettigheder i produktion.
- **XSS:** Alle rumnavne vises med `textContent`. Ingen databaseværdier sættes ind som HTML.
  Content Security Policy tillader kun lokale scripts og styles og afviser indlejrede scripts.
- **CSRF:** Spring Securitys CSRF-beskyttelse er aktiv. Dashboardet har kun læsende GET-kald;
  det opretter eller ændrer ingen data. POST uden token giver 403. POST med gyldigt token
  afvises også, da skriveadgang ikke er tilladt. Et fremtidigt skrive-endpoint skal sende CSRF-token.
- Java-serveren og Docker-portene bindes til localhost til lokal demonstration.

## Test og eksamensdemo

Start PostgreSQL, dashboardet og gRPC-serveren som beskrevet ovenfor. Kør derefter
testene i en separat terminal mod **http://localhost:8081**:

```powershell
mvn test
mvn package
```

`DashboardTest` er en simpel HTTP-integrationstest med Given–When–Then. Den starter
ingen server og bruger hverken Spring-testkontekst, MockMvc eller mocks.
Den tester fire scenarier: forsiden giver 200, samme SSE-forbindelse modtager to
`rooms`-events med JSON-lister, POST uden CSRF-token giver 403, og POST med ugyldigt
token giver 403. Forbindelserne lukkes efter testen. Der er fem sekunders netværkstimeout,
så testen fejler, hvis dashboardet eller SSE-strømmen ikke svarer.

gRPC-serveren bruges til at oprette rum i demonstrationen. Selve HTTP-testene kalder
kun dashboardet og kræver derfor teknisk set kun dashboardet og PostgreSQL.
De kan også bestå med en tom database; nye rum fra gRPC verificeres manuelt nedenfor.
`mvn package` kører også testene og kræver derfor den kørende applikation.
En JAR kan bygges før opstart med `mvn package -DskipTests`.

Manuel demonstration:

1. Åbn dashboardet i to faner.
2. Opret et nyt rum gennem gRPC-klienten. Vis at begge faner opdateres automatisk.
3. Vis rækken i pgAdmin: `SELECT * FROM chat_rooms ORDER BY created_at;`.
4. Opret et rum med navnet `<img src=x onerror=alert(1)>`. Det skal vises som tekst uden en popup.
5. Prøv et SQL-lignende rumnavn, eksempelvis `'); DROP TABLE chat_rooms; --`. Det skal gemmes som et normalt navn.
6. Kør `curl.exe -i -X POST http://localhost:8081/api/rooms/events` og vis status 403.
7. Genindlæs siden og vis, at eksisterende rum indlæses igen.

Hvis listen ikke opdateres: tjek at begge Java-projekter bruger samme database,
at Docker kører, og at gRPC-serveren faktisk har oprettet rummet.

Tidligere verificeret lokalt: den kørbare JAR bygges, og et rum
oprettet gennem den eksisterende gRPC-klient blev modtaget på en allerede åben
SSE-forbindelse mod Docker-databasen. GET på dashboardet gav 200, og POST uden
CSRF-token gav 403. XSS-demonstrationen ovenfor er en manuel browsertest.

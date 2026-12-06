# GraphQL eksamensprojekt

Lille bog-API i Java 17 med Netflix DGS, Spring Boot, Spring Security og PostgreSQL.
To offentlige queries, login/logout og to mutations for autentificerede brugere.
Databasen starter med 50 virkelige bogtitler og deres forfattere. Flyway indlæser dem automatisk ved opstart, også i en eksisterende database.
Ingen frontend. Alle API-kald sendes til `POST http://localhost:8080/graphql` med JSON.

## Start projektet

Krav: Java 17 eller nyere, Maven og Docker Desktop med Linux-containere.
Kør fra projektets rod:

```powershell
docker compose -f p1database/compose.yaml up -d
mvn spring-boot:run
```

Åbn `api.http` i VS Code med REST Client. Kør de seks kald fra toppen med "Send Request".
Navngivne requests genbruger automatisk login-token og id på den oprettede bog.
Hvert kald står én gang. Kommentarerne beskriver forventet svar og ændringer til negative tests.
Kør fejltesten manuelt, kontrollér svaret og ret værdien tilbage. Der er ingen automatiske assertions.

Demobruger: `student` / `ExamPassword123!`.
Token udløber efter en time. Kør login igen ved udløb.

```powershell
mvn clean verify
```

Denne kommando bygger projektet. API-adfærd kontrolleres via HTTP-filen mod den kørende database og app.

## Læserækkefølge

Egne mapper er nummereret. Maven-standardmapper (`src/main/java`, `src/main/resources`)
beholder deres navne, så IDE og byggeværktøj genkender dem. Java-pakker bruger `p1model`
frem for mellemrum og parenteser, fordi de skal være gyldige pakkenavne.

1. `p1database/compose.yaml`: starter PostgreSQL og pgAdmin.
2. `src/main/resources/p1database`: SQL-migration, der opretter tabeller og bøger.
3. `src/main/resources/p2schema`: SDL, som definerer API-kontrakten.
4. `src/main/java/dk/exam/p1model`: Book, AppUser og AuthToken repræsenterer tabellerne.
5. `src/main/java/dk/exam/p2repository`: JPA læser og skriver med parameterbinding.
6. `src/main/java/dk/exam/p3service`: bogregler, login, hashing og tokenudløb.
7. `src/main/java/dk/exam/p4security`: bearer-filter og adgangskontrol.
8. `src/main/java/dk/exam/p5graphql`: forbinder SDL-felter med services og sikre fejlbeskeder.
9. `src/main/java/dk/exam/p6demodata`: opretter demobrugeren med BCrypt-hash.
10. `api.http`: demonstrerer kravene med positive og negative tests.

`p0startup/GraphqlExamApplication` er startpunktet. Læs den først for overblik,
men forklar de øvrige pakker i rækkefølge. `application.properties` samler konfigurationen.

Requestens vej: HTTP → BearerTokenFilter → DataFetcher → Service → Repository → PostgreSQL.

## pgAdmin

Åbn http://localhost:5050 og log ind med `admin@example.com` / `localadmin`.
Registrér en server med navn `Exam database` og disse Connection-værdier:

| Felt | Værdi |
|---|---|
| Host | postgres |
| Port | 5432 |
| Database | bookdb |
| Username | bookuser |
| Password | localpassword |

`postgres` er Docker-servicens navn. Java kører på værten og bruger derfor `localhost`.
Tabellerne findes under Databases → bookdb → Schemas → public → Tables.
Docker-volumes bevarer data ved genstart. `docker compose -f p1database/compose.yaml down`
stopper containerne uden at slette data.

## Sikkerhed, som du skal kunne forklare

- **Password:** BCrypt er et saltet, langsomt password-hash. Passwords gemmes aldrig i klartekst.
- **Token:** SecureRandom genererer 32 tilfældige bytes. Klienten får tokenet, databasen får
  kun SHA-256-hashet. Hurtig SHA-256 passer til tilfældige tokens med høj entropi, ikke passwords.
- **Login:** giver samme fejl for forkert password og ukendt bruger. Ingen tokens logges.
- **Logout:** sletter tokenets databasepost. Filteret kontrollerer database og udløbstid på hver request.
- **Adgang:** `@PreAuthorize` beskytter createBook, deleteBook og logout på serveren.
- **SQL-injection:** JPA binder parametre; input sammenkædes aldrig med SQL. Apostroffer er tilladt i bogtitler.
- **XSS:** API'et returnerer JSON og accepterer kun ren tekst med længdegrænser; HTML-markering afvises.
  En fremtidig frontend skal vise tekst med escaping, fx `textContent`, aldrig `innerHTML`.
- **CSRF:** Der er ingen login-cookies, HTTP Basic eller sessioner. Browseren vedhæfter ikke bearer-tokenet
  automatisk. Endpointet kræver POST og JSON og afviser andre origins end localhost:8080.
  CSRF-filteret er derfor slået fra for denne tokenmodel. CORS alene er ikke CSRF-beskyttelse.
- **Fejl:** GraphQL kan returnere HTTP 200 med `errors`. Ugyldigt bearer-token giver HTTP 401.
  Interne databasefejl og stacktraces sendes ikke til klienten.

De indbyggede credentials og HTTP er til lokal eksamensdemo. Ved hosting anvendes HTTPS,
hemmeligheder via miljøvariabler og begrænsning af loginforsøg. Miljøvariabler:
`DB_URL`, `DB_USER`, `DB_PASSWORD`. Demobrugerens brugernavn og password står tydeligt som
`DEMO_USERNAME` og `DEMO_PASSWORD` øverst i `DemoDataInitializer`. De bruges kun ved
oprettelsen; ændringer påvirker ikke en bruger, der allerede ligger i databasen.

## Demo til eksamen

1. Vis SDL og de to queries.
2. Vis afvist oprettelse uden token.
3. Log ind og vis bearer-headeren og token-hashet i pgAdmin.
4. Opret og slet en bog.
5. Vis negative tests for forkert login, SQL-injection, XSS og CSRF.
6. Log ud og vis, at det gamle token bliver afvist.

Bevidste afgrænsninger: ingen registrering, roller, frontend eller ejerskab på bøger.
Alle autentificerede brugere må administrere alle bøger.

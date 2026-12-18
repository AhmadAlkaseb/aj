# RESTful bogkatalog

Et simpelt REST API til et bogkatalog, skrevet i Java 17 med Javalin. API'et sender data som JSON og bruger PostgreSQL og Hibernate til at gemme bøger, forfattere og kategorier.

## Hvad kan programmet?

- Hente bøger, forfattere og kategorier med søgning og sideinddeling.
- Oprette, opdatere og slette bøger.
- Logge ind via Keycloak og beskytte API'et med JWT. Redis gemmer login-state og tilbagekaldte tokens.
- Fordele data på tre databaser (shards) og samle dem i et data warehouse via ETL (Extract, Transform, Load).

En forfatters ID bestemmer, hvilken shard forfatteren og vedkommendes bøger ligger på. Kategorier kopieres til alle tre shards. API'et arbejder med data i shards, mens warehouse indeholder en samlet kopi fra ETL-kørslen ved opstart.

## Start programmet

Du skal have Java 17 eller nyere, Maven og Docker installeret.

1. Start PostgreSQL, Redis og Keycloak fra projektets `restful`-mappe:

   ```sh
   docker compose -f ../compose.yaml up -d postgres redis keycloak
   ```

2. Vent, til tjenesterne er klar, og start programmet:

   ```sh
   mvn compile exec:java
   ```

3. Åbn login-siden: <http://localhost:7070/api/v1/auth>.

Keycloak skal have realm `bookcatalog` og klient `book-api` med callback-adressen `http://localhost:7070/api/v1/auth/callback`. Compose-filen indlæser realm-konfigurationen fra `../docker/keycloak`.

**Ved hver opstart nulstilles bogkatalogets startdata til 50 bøger, 50 forfattere og 50 kategorier. Data fordeles derefter på shards og indlæses i warehouse.**

Standardopsætningen bruger PostgreSQL på port `5432`, Redis på `6379` og Keycloak på `8080`. Databaserne hedder `bookcatalog`, `shard0`, `shard1`, `shard2` og `warehouse`, og databasebrugeren er `bookuser` med adgangskoden `bookpass`.

Adresser og database-login kan ændres med miljøvariablerne `DB_URL`, `SHARD_0_URL`, `SHARD_1_URL`, `SHARD_2_URL`, `WAREHOUSE_URL`, `DB_USER`, `DB_PASSWORD`, `REDIS_URL`, `KEYCLOAK_ISSUER` og `API_URL`.

## Brug API'et

Alle adresser nedenfor har præfikset `http://localhost:7070/api/v1`. Kald til bøger, forfattere og kategorier kræver headeren `Authorization: Bearer <token>`.

| Metode | Adresse | Funktion |
| --- | --- | --- |
| GET | `/books`, `/authors`, `/categories` | Hent en liste |
| GET | `/books/{id}`, `/authors/{id}`, `/categories/{id}` | Hent én ressource |
| POST | `/books` | Opret en bog |
| PUT | `/books/{id}` | Opdater en bog |
| DELETE | `/books/{id}` | Slet en bog |
| DELETE | `/auth/tokens/{tokenId}` | Tilbagekald et token |

Lister understøtter fx `/books?search=Harry&page=0&size=10`. Første side er `0`. En bog oprettes med JSON-felterne `title`, `authorId` og `categoryId`. Forfattere og kategorier bruger UUID'er, mens bogens ID består af forfatterens UUID og bogens UUID adskilt af `_`.

Se [api.http](api.http) for eksempler på API-kald. Filen læser `BOOK_API_TOKEN` og `BOOK_API_TOKEN_ID` fra en lokal `.env`-fil.

## Projektets opbygning

| Mappe i `src/main/java` | Ansvar |
| --- | --- |
| `p1_persistence` | Datamodeller og startdata |
| `p2_dao` | Læsning og skrivning i databaserne |
| `p3_controller` | Behandling af requests og opbygning af svar |
| `p4_routes` | API-adresser og HTTP-metoder |
| `p5_security` | Login, JWT, Redis samt CSRF- og XSS-beskyttelse |
| `p6_etl` | Databaseforbindelser, sharding og ETL til warehouse |

`Main.java` forbinder delene, klargør data og starter serveren på port `7070`.

# Dag 4 – korte eksamenssvar

Udvalgte spørgsmål: **praktik 16, 17, 20 og 21**, samt **teori 23, 24, 25, 39, 40 og 41**. Kodeeksemplerne er uddrag fra projekterne.

## Praktik 16 – Explain the GraphQL API queries (show in code)

Queries læser data. Projektet har `books`, der henter alle bøger sorteret efter ID, og `book(id)`, der henter én bog. Begge kan kaldes uden login, men HTTP POST kræver stadig CSRF-token.

Kilde: [BookController.java](graphql/src/main/java/p3_controller/BookController.java), linje 15–23.

```java
@DgsQuery
public List<Book> books() {
    return books.findAll(org.springframework.data.domain.Sort.by("id"));
}

@DgsQuery
public Book book(@InputArgument("id") String id) {
    return books.findById(Integer.valueOf(id)).orElse(null);
}
```

`@DgsQuery` forbinder schemaets felter med Java-metoderne. `@InputArgument` modtager argumentet, og repositoryet læser PostgreSQL via JPA. Et ukendt, gyldigt heltals-ID giver `null`; et ID, der ikke kan konverteres til `Integer`, giver en fejl.

```graphql
query ($id: ID!) {
  book(id: $id) { title author }
}
```

Klienten sender fx `{"id":"2"}` som variables og modtager kun `title` og `author`. Repositoryet henter dog stadig hele bog-entiteten; feltvalget reducerer svaret, ikke automatisk SQL-forespørgslen.

## Praktik 17 – Explain the GraphQL API mutations (show in code)

Mutationer udfører handlinger, fx oprettelse og sletning. `createBook` og `deleteBook` kræver en autentificeret bruger via `@PreAuthorize`.

Kilde: [BookController.java](graphql/src/main/java/p3_controller/BookController.java), linje 25–37.

```java
@DgsMutation
@PreAuthorize("isAuthenticated()")
public Book createBook(@InputArgument("title") String title, @InputArgument("author") String author) {
    return books.save(new Book(validateText(title, 150), validateText(author, 100)));
}

@DgsMutation
@PreAuthorize("isAuthenticated()")
public boolean deleteBook(@InputArgument("id") String id) {
    int bookId = Integer.valueOf(id);
    if (!books.existsById(bookId)) return false;
    books.deleteById(bookId);
    return true;
}
```

`validateText` afviser blank tekst, for lange værdier, markup og kontroltegn. `save` gemmer bogen, og klienten vælger felterne fra den returnerede bog. Sletning returnerer `true`, hvis bogen blev slettet, og `false`, hvis den ikke fandtes.

```graphql
mutation {
  createBook(title: "Eksamensbogen", author: "Student") { id title }
}
```

[AuthController.java](graphql/src/main/java/p3_controller/AuthController.java), linje 14–26, implementerer også mutationerne `login` og `logout`. Login returnerer et bearer-token; logout kræver login og tilbagekalder det aktuelle token. Schemaet beskriver typerne, mens Java-koden håndhæver adgangskontrollen.

## Praktik 20 – Explain the GraphQL API's SDL code

SDL betyder **Schema Definition Language** og beskriver API'ets kontrakt: typer, felter, argumenter og returtyper.

Kilder: [routes.graphqls](graphql/src/main/java/p4_routes/routes.graphqls), linje 1–11; [books.graphqls](graphql/src/main/java/p1_persistence/model/books.graphqls), linje 1–5.

```graphql
type Query {
    books: [Book!]!
    book(id: ID!): Book
}

type Mutation {
    login(username: String!, password: String!): String!
    logout: Boolean!
    createBook(title: String!, author: String!): Book!
    deleteBook(id: ID!): Boolean!
}

type Book {
    id: ID!
    title: String!
    author: String!
}
```

`!` betyder non-null. `[Book!]!` er en liste, der hverken må være `null` eller indeholde `null`; en tom liste er tilladt. `book` kan derimod returnere `null`, men argumentet `id` er obligatorisk. `ID` er en identifikator, som returneres som en JSON-streng; vores resolver kræver desuden, at den kan konverteres til et heltal.

Schemaet validerer forespørgsler før udførelse, fx ukendte felter eller manglende argumenter. Der er ingen `Subscription`-type i projektet. Schemafilerne indlæses fra de to mapper via [application.properties](graphql/src/main/resources/application.properties), linje 8–9.

## Praktik 21 – Run the GraphQL API tests and explain request and response data formats

Testkaldene findes i [api.http](graphql/api.http). De er kørt mod den lokale API den **29. december 2026**, med port `18081` i stedet for filens `8081`.

Start PostgreSQL fra eksamensmappen og API'et fra `graphql`:

```powershell
docker compose up -d postgres
cd graphql
mvn spring-boot:run '-Dspring-boot.run.arguments=--server.port=18081'
```

Sæt `@baseUrl = http://localhost:18081` i HTTP-klienten ved denne demonstration. Hent først `/csrf`, og behold sessionscookien. Alle efterfølgende POST-kald skal have det tilhørende `X-CSRF-TOKEN`. Beskyttede mutationer kræver desuden `Authorization: Bearer <token>` fra login.

| Kald | Observeret resultat |
| --- | --- |
| `GET /csrf` | `200`, CSRF-token og session |
| `books` | `200`, 55 bøger i `data.books` |
| `book(id: "2")` | `200`, `Den lille prins` i `data.book` |
| `login` | `200`, bearer-token i `data.login` |
| `createBook` | `200`, testbogen `Dag4 test` med ID `61` |
| `deleteBook(id: "61")` | `200`, `data.deleteBook: true` |
| `logout` | `200`, `data.logout: true` |

Testbogen blev slettet igen. Antal bøger og nye ID'er afhænger af databasens tilstand. Kommentaren i HTTP-filens test 02 nævner ID 1, men det faktiske request sender ID 2.

Request-formatet er HTTP med JSON, som indeholder GraphQL-tekst og eventuelle variables:

```http
POST /graphql
Content-Type: application/json
X-CSRF-TOKEN: <csrf-token>
Cookie: JSESSIONID=<session-id>

{
  "query": "query ($id: ID!) { book(id: $id) { id title author } }",
  "variables": {"id": "2"}
}
```

`query` indeholder operationen, og `variables` indeholder argumentværdierne. Argumentet er her en GraphQL-variable, ikke en URL-queryparameter. Ved mutationer bruges også JSON-feltet `query`, selv om operationen starter med `mutation`.

Observeret svar, HTTP `200` med `Content-Type: application/json`:

```json
{
  "data": {
    "book": {
      "id": "2",
      "title": "Den lille prins",
      "author": "Antoine de Saint-Exupery"
    }
  }
}
```

Svaret følger de valgte felter og lægger resultatet under `data`. GraphQL kan returnere udførelsesfejl i et `errors`-array sammen med HTTP `200`; kontrollér derfor også JSON-indholdet. [GraphqlErrorHandler.java](graphql/src/main/java/p3_controller/GraphqlErrorHandler.java), linje 16–31, omsætter exceptions til generiske fejlbeskeder. Fejl i HTTP-sikkerhedsfiltrene kan i stedet afvise kaldet før GraphQL, fx med `403` ved manglende CSRF-token.

Projektet har også en automatiseret CSRF-test i [CsrfProtectionTest.java](graphql/src/test/java/p5_security/csrf/CsrfProtectionTest.java). Den køres med `mvn test` fra `graphql` og kontrollerer bl.a., at token og session skal passe sammen. Kørslen gav **BUILD SUCCESS: 1 test, 0 fejl**. Det er en separat sikkerhedstest, ikke en fuld test af GraphQL-operationerne.

## Teori 23 – Explain the problems of overfetching and underfetching and how GraphQL solves them

**Overfetching** er at hente flere data, end klienten skal bruge. **Underfetching** er, at ét svar mangler nødvendige data, så klienten må sende flere requests.

```graphql
{ books { title } }
```

Her får klienten kun titler og undgår overfetching af `id` og `author` i svaret. Et GraphQL-schema med relationer kan også lade klienten hente fx bøger og deres forfatterdata i ét request og dermed mindske underfetching.

Projektets `author` er dog en streng, ikke en relation til en `Author`-type. GraphQL reducerer heller ikke automatisk databasearbejdet; dårlige resolvere kan give N+1-forespørgsler, som fx kan begrænses med batching og DataLoader.

## Teori 24 – Explain how do GraphQL APIs work, including their operations, and advantages and disadvantages

Klienten sender en operation til typisk ét endpoint, `/graphql`. Serveren parser og validerer operationen mod schemaet, kalder resolvere og returnerer data med samme feltstruktur som forespørgslen.

| Operation | Formål | Eksempel |
| --- | --- | --- |
| Query | Læse data | `books` |
| Mutation | Ændre data eller udføre handlinger | `createBook`, `login` |
| Subscription | Modtage løbende opdateringer | Nye chatbeskeder; ikke implementeret her |

Fordelene er præcist feltvalg, en typet kontrakt og mulighed for at samle relaterede data i ét request. Det passer godt til forskellige klienter, der har forskellige databehov.

Ulemperne er mere kompleks adgangskontrol, risiko for dyre eller dybt indlejrede forespørgsler og N+1-problemer. Almindelig HTTP-caching er mindre ligetil ved POST til samme URL. Pagination, grænser for kompleksitet og caching skal designes eksplicit; projektets `books` returnerer fx alle bøger uden pagination.

## Teori 25 – How is a GraphQL API's syntax specified?

GraphQL-specifikationen definerer sprogets grammatik og udførelsesregler. Det enkelte API bruger SDL til at beskrive sine tilladte typer, felter, argumenter og operationer.

```graphql
# Schema: hvad API'et tilbyder.
type Query {
  book(id: ID!): Book
}

# Klientens operation: hvad der ønskes fra kontrakten.
query FindBook($id: ID!) {
  book(id: $id) { title }
}
```

`FindBook` er operationens navn, `$id` er en variable, og `{ title }` er feltvalget. Variablen sendes separat som fx `{"id":"2"}`. GraphQL-syntaksen er ikke JSON; i projektet pakkes den som en streng i en JSON-request, og svaret er også JSON.

## Teori 39 – Explain the difference between replication, partitioning, and sharding, and when to use each one

| Begreb | Hvad sker der? | Hvornår bruges det? |
| --- | --- | --- |
| Replication | De samme data kopieres til flere instanser | Høj tilgængelighed og flere læsekapaciteter |
| Partitioning | Data opdeles i mindre dele, fx efter rækker eller kolonner | Håndtering af store tabeller og mere målrettede opslag |
| Sharding | Horisontale partitioner fordeles mellem selvstændige databaseinstanser | Fordeling af lager og læse-/skrivebelastning |

Replication fordeler ikke nødvendigvis skrivebelastningen og kræver håndtering af konsistens og forsinkelse. Partitioning kan ske inden for én database. Sharding kræver routing og gør joins og transaktioner på tværs af shards vanskeligere. Man kan kombinere sharding med replication af hver shard.

I `restful` routes forfattere og bøger til `shard0`, `shard1` eller `shard2`, mens kategorier kopieres til alle tre. Alle databaser kører i samme PostgreSQL-container i demoen, så opdelingen giver ikke i sig selv flere maskiners kapacitet eller fejltolerance.

Kilde: [ShardRouting.java](restful/src/main/java/p6_etl/sharding/ShardRouting.java), linje 10–14.

## Teori 40 – Explain the difference between leader-leader replication and leader-follower replication

**Leader-follower:** Én leader modtager writes og replikerer ændringer til followers. Followers kan bruges til læsning og eventuelt overtage ved fejl. Det gør konfliktstyring enklere, men leaderen kan være en flaskehals; asynkrone followers kan returnere gamle data.

**Leader-leader:** Flere leaders accepterer writes og replikerer til hinanden. Det kan give lokale writes i flere datacentre og bedre mulighed for fortsat skrivning ved forbindelsesproblemer. Til gengæld kan samtidige ændringer af samme data skabe konflikter, som kræver en eksplicit løsning.

```text
Leader-follower: klient skriver → leader → follower
Leader-leader:   klient A → leader A ↔ leader B ← klient B
```

Leader-follower passer ofte til systemer med én primær skriveregion. Leader-leader passer til flere aktive regioner, når konfliktreglerne kan defineres. Synkron replication venter på bekræftelse og øger latenstiden; asynkron replication kan miste endnu ikke kopierede writes ved failover. Projektets tre shards er ikke en leader-leader-opsætning: de indeholder forskellige forfattere og bøger.

## Teori 41 – Explain the difference between vertical and horizontal partitioning, as well as horizontal partitioning strategies

**Vertikal partitioning** opdeler kolonner, fx `User(id, name)` og `UserSecrets(id, password_hash)`. Det kan adskille adgang og gøre hyppige opslag mindre, men kræver joins for at samle en hel bruger. Det er noget andet end vertikal skalering, hvor én maskine får flere ressourcer.

**Horisontal partitioning** opdeler rækker med samme struktur, fx forfattere fordelt på tre shards.

| Strategi | Fordeling | Fordel og ulempe |
| --- | --- | --- |
| Range | Intervaller, fx dato eller ID | Gode intervalopslag; nye data kan samle sig i én partition |
| Hash | Hash af en nøgle | Typisk jævn fordeling; intervalopslag kan kræve alle shards |
| List | Bestemte værdier, fx lande | Tydelig placering; grupper kan blive meget forskellige i størrelse |
| Directory | Et register mapper nøgle til shard | Fleksibel flytning; registeret skal vedligeholdes og være tilgængeligt |

Projektet bruger hash-baseret routing:

```java
return Math.floorMod(authorId.hashCode(), 3);
```

Kilde: [ShardRouting.java](restful/src/main/java/p6_etl/sharding/ShardRouting.java), linje 10–14. Forfatterens UUID bestemmer shard, og bøger følger forfatteren. Det holder relationen lokal, men en meget aktiv forfatter kan skabe skæv belastning. Ændres antal shards i modulo-beregningen, skal data omfordeles; consistent hashing kan begrænse, hvor mange nøgler der flyttes.

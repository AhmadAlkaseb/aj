# Dag 1 – korte eksamenssvar

Udvalgte spørgsmål: **praktik 3–8 og 29–31**, samt **teori 18, 19 og 10–14**. Kodeeksemplerne er uddrag fra projekterne; `…` markerer udeladt kode.

## Praktik 3 – Explain URL naming for the REST API

URL'er navngiver ressourcer med navneord i flertal. HTTP-metoden bestemmer handlingen; `{id}` udpeger én ressource.

Kilde: [Routes.java](restful/src/main/java/p4_routes/Routes.java), linje 24–35.

```java
app.get(BASE_PATH + "/books", bookController::findAll);
app.get(BASE_PATH + "/books/{id}", bookController::findById);
app.post(BASE_PATH + "/books", bookController::create);
app.put(BASE_PATH + "/books/{id}", bookController::update);
app.delete(BASE_PATH + "/books/{id}", bookController::delete);
```

Fx læser `GET /api/v1/books` bøger, mens `POST` på samme URL opretter en bog.

## Praktik 4 – How is a specific API preventing SQL-injection, XSS, and/or CSRF?

SQL-injection modvirkes ved at binde værdier som parametre. XSS begrænses med sikkerhedsheaders og HTML-escaping; CSRF med kontrol af browserens afsenderheaders og OAuth-state.

Kilder: [BookDAO.java](restful/src/main/java/p2_dao/BookDAO.java), linje 35–36; [XssProtection.java](restful/src/main/java/p5_security/xss/XssProtection.java), linje 16–18; [CsrfProtection.java](restful/src/main/java/p5_security/csrf/CsrfProtection.java), linje 27–29.

Parameterbinding holder input adskilt fra forespørgslen. Headers fjerner ikke HTML fra JSON: klienten skal stadig vise data sikkert. Manglende Origin accepteres, så kontrollen suppleres af bearer-autentifikation og OAuth-state.

## Praktik 5 – How is the REST API enforcing HATEOAS? Show in code

Svar indeholder `_links`, så klienten kan finde relaterede ressourcer og næste side gennem API'ets svar.
Projektet understøtter dermed navigation med links; det tvinger ikke klienten til at bruge dem.

Kilder: [Hateoas.java](restful/src/main/java/p3_controller/Hateoas.java), metoden `pageLinks`; [BookController.java](restful/src/main/java/p3_controller/BookController.java), metoden `toResponse`.

```java
links.put("self", link(pageUrl(resource, search, page, size)));
links.put("first", link(pageUrl(resource, search, 0, size)));
if (hasNext) {
    links.put("next", link(pageUrl(resource, search, page + 1, size)));
}
```

`self` peger på den aktuelle side. `next` medsendes kun, når der findes flere resultater; bogsvar har også links til forfatter og kategori.

## Praktik 6 – Explain how pagination and filtering has been implemented in the REST API (show code)

`GET /api/v1/books?search=harry&page=0&size=10` søger i titlen og returnerer første side.
`page` er mindst 0, og `size` er 1–100 med standardværdi 10.

Kilder: [BookController.java](restful/src/main/java/p3_controller/BookController.java), `findAll`; [BookDAO.java](restful/src/main/java/p2_dao/BookDAO.java), linje 23–42.

```java
String term = search == null ? "" : search.toLowerCase(Locale.ROOT);
// JPQL-filter: where locate(:search, lower(e.title)) > 0
// Forespørgslen binder term med setParameter("search", term).
all.sort(Comparator.comparing(e -> e.getId().toString()));
return all.stream().skip(offset).limit(size).toList();
```

Alle tre shards filtreres, hvorefter resultaterne sorteres samlet og siden udvælges. Det giver fælles pagination, men indlæser alle match i hukommelsen og skalerer derfor begrænset.

## Praktik 7 – Explain how versioning is implemented in the REST API (show code)

REST-API'et bruger versionsnummer i URL'en. Alle ressourcer får det fælles præfiks `/api/v1`.

Kilde: [Routes.java](restful/src/main/java/p4_routes/Routes.java), linje 9.

```java
public static final String BASE_PATH = "/api/v1";
```

En fremtidig inkompatibel kontrakt kan få `/api/v2`. Projektet implementerer aktuelt kun v1.

## Praktik 8 – Why did you choose the versioning scheme that you chose?

URL-versionering gør kontrakten synlig og nem at afprøve i browseren og i `restful/api.http`.
Det er enkelt til dette projekt; ulempen er flere routes og vedligeholdelse, hvis flere versioner skal leve samtidigt.

```http
GET /api/v1/books?page=0&size=10
```

Versionen vælges direkte i stien uden en særlig versionsheader.

## Praktik 29 – Run and showcase the ETL process

ETL læser tre shards, validerer placering og relationer, normaliserer bogtitler og indlæser warehouse.
Processen kaldes automatisk i [Main.java](restful/src/main/java/Main.java), linje 23, før serveren starter.

## Praktik 30 – Explain your implementation of hash-based sharding

Forfatterens UUID hashes til shard 0, 1 eller 2. Bøger placeres sammen med deres forfatter, så relationen kan håndteres lokalt.

Kilde: [ShardRouting.java](restful/src/main/java/p6_etl/sharding/ShardRouting.java), linje 10–14 og metoden `forBook`.

```java
return Math.floorMod(authorId.hashCode(), 3);
// forBook bruger forfatterens UUID fra bogens sammensatte ID.
```

Samme forfatter giver altid samme shard; `floorMod` håndterer negative hashværdier. Flere shards kræver omfordeling, fordi modulo ændres. Kategorier kopieres til alle tre shards.

## Praktik 31 – Explain the strategy used to consolidate the data in the ETL process

Warehouse samler data med nøglen `(source_shard, source_id)`, så kilde-ID'er ikke kolliderer.
Upsert opdaterer eksisterende rækker, mens `seen_run` bruges til at slette rækker, der er forsvundet fra kilderne.

Kilde: [WarehouseEtlService.java](restful/src/main/java/p6_etl/warehouse/WarehouseEtlService.java), metoderne `run`, `createSchema` og `loadNames`.

```sql
ON CONFLICT (source_shard, source_id) DO UPDATE SET
    title=EXCLUDED.title, title_normalized=EXCLUDED.title_normalized,
    author_id=EXCLUDED.author_id, category_id=EXCLUDED.category_id,
    seen_run=EXCLUDED.seen_run
```

Titler normaliseres med `strip().toLowerCase(Locale.ROOT)`, mens originalen bevares. Hele load sker i én transaktion med rollback ved fejl; extract har et stabilt snapshot pr. shard, men ikke ét fælles tidspunkt på tværs af shards. Kategorikopier bevares pr. kilde og deduplikeres ikke globalt.

## Teori 18 – What makes an API RESTful? What transport media does a REST API use? What formats does a REST API support?

REST bygger på klient/server, stateless requests, cache-regler, lagdeling og en ensartet grænseflade med ressourcer, repræsentationer og hypermedielinks. Code-on-demand er valgfrit.
REST er en arkitekturstil, typisk over HTTP(S); repræsentationer kan være JSON, XML, HTML eller andre medietyper.

```http
GET /api/v1/books?page=0&size=10
Authorization: Bearer <token>
Accept: application/json
```

I `restful` bruges HTTP-metoder og JSON; `_links` gør det muligt at navigere mellem ressourcer. JSON alene gør ikke et API RESTful.

## Teori 19 – Discuss statelessness in a REST API

Hvert request skal indeholde den nødvendige kontekst, fx bearer-token og ressource-ID; serveren skal ikke huske klientens tidligere navigation.
Det gør skalering nemmere, fordi forskellige serverinstanser kan behandle successive requests.

```http
GET /api/v1/books
Authorization: Bearer <token>
```

REST-projektet modtager tokenet ved hvert beskyttet kald. Databaser og Redis til token-revocation er stadig tilladt: statelessness betyder ikke, at serveren ingen data må gemme. Login-flowet har separat midlertidig OAuth-state.

## Teori 10 – Explain the modular monolith application pattern in regard to system integration, including potential applications

Én deploybar applikation opdeles i moduler med klare grænser og interne kontrakter. Integration mellem moduler foregår typisk som metodekald.
Fordelen er enkel drift og lokale transaktioner; ulempen er fælles deployment og risiko for tæt kobling. Velegnet til fx et samlet bogkatalog.

```text
Bogmodul → Forfattermodulets offentlige interface
Begge kører i samme applikation.
```

`restful` er én applikation, men `p1`–`p6` opdeler primært tekniske lag. Det dokumenterer ikke i sig selv en modular monolith med selvstændige domænemoduler.

## Teori 11 – Explain the microkernel application pattern in regard to system integration, including potential applications

En lille kerne udvides med plugins gennem stabile interfaces. Det passer til fx en integrationsplatform med forskellige importformater.
Plugins gør systemet udvideligt, men kræver styring af kompatibilitet, fejl og adgang til kernen.

```java
// Illustrativt eksempel – ikke implementeret i projekterne.
interface ImportPlugin {
    void importData();
}
```

Kernen kan kalde samme interface for en CSV- eller XML-importer. Projekternes Maven-afhængigheder er ikke i sig selv et microkernel-design.

## Teori 12 – Explain the CQRS application pattern in regard to system integration, including potential applications

CQRS adskiller skrivning (commands) fra læsning (queries), så modeller og skalering kan tilpasses hver opgave.
Det er nyttigt ved fx mange rapportforespørgsler; separate datalagre giver ekstra kompleksitet og ofte forsinket konsistens.

```text
Command: opret bog → operationelle shards
Query: rapport → warehouse
```

REST-projektets shards og ETL-warehouse illustrerer forskellige skrive- og analysebehov. REST-læsninger går dog også til shards, så projektet er ikke en fuld CQRS-implementering.

## Teori 13 – Explain the event sourcing application pattern in regard to system integration, including potential applications

Event sourcing gemmer en sekvens af hændelser som sandhedskilde; aktuel tilstand beregnes ved at afspille dem.
Det er nyttigt til historik og revision, men kræver håndtering af eventversioner, genafspilning og eventuelt snapshots.

```text
BogOprettet(id, titel) → BogTitelÆndret(id, nyTitel)
Afspil hændelserne → bogens aktuelle tilstand.
```

Eksemplet er illustrativt. `restful` opdaterer den aktuelle databasetilstand, og ETL læser snapshots; det er ikke event sourcing. SSE eller chatbeskeder er heller ikke automatisk event sourcing.

## Teori 14 – Explain what is a Service-Oriented Architecture, and specify the function or the service provider, service requester, and service broker

SOA organiserer funktionalitet som tjenester med tydelige kontrakter, der kan bruges på tværs af systemer.
Provider tilbyder tjenesten, requester kalder den, og broker registrerer eller formidler oplysninger, så tjenester kan findes.

```text
Provider → registrerer kontrakt hos broker
Requester → finder provider via broker → kalder tjenesten
```

`soap` kan ses som provider, og en SOAP-klient som requester. WSDL beskriver kontrakten; en broker kan fx være et serviceregister. En WSDL-fil er ikke selv en broker, og projekterne kræver ikke en sådan for direkte kald.

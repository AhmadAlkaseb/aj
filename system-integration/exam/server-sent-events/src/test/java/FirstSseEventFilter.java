import io.restassured.builder.ResponseBuilder;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.http.Header;
import io.restassured.http.Headers;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.stream.Collectors;

public final class FirstSseEventFilter implements Filter {
    @Override
    // request indeholder HTTP-kaldet; response indeholder forventninger til svaret.
    // context kan føre kaldet videre i filterkæden, men her håndterer filteret selv HTTP-kaldet.
    public Response filter(FilterableRequestSpecification request,
                           FilterableResponseSpecification response, FilterContext context) {

        // Filteret understøtter kun GET, som bruges til at åbne SSE-forbindelsen.
        if (!"GET".equals(request.getMethod())) throw new IllegalArgumentException("SSE kræver GET");

        // Gem forbindelsen uden for try-blokken, så den kan lukkes i finally, også ved fejl.
        HttpURLConnection connection = null;

        // Opret og konfigurér forbindelsen. Eventuelle IO-fejl håndteres i catch-blokken.
        try {
            // Opret et HTTP-forbindelsesobjekt til testens URL. Selve netværkskaldet sker senere.
            connection = (HttpURLConnection) URI.create(request.getURI()).toURL().openConnection();

            // Brug samme HTTP-metode som i testen, her GET.
            connection.setRequestMethod(request.getMethod());
            
            // Vent højst fem sekunder på at oprette forbindelsen.
            connection.setConnectTimeout(5000);
            
            // Vent højst ti sekunder på data ved en blokerende læsning, så testen ikke hænger uendeligt.
            connection.setReadTimeout(10000);

            // Følg ikke redirects automatisk, så testen kan kontrollere serverens oprindelige svar.
            connection.setInstanceFollowRedirects(false);
            
            // Kopiér testens request-headers, fx Accept: text/event-stream, til HTTP-forbindelsen.
            for (Header header : request.getHeaders()) {
                // Tilføj headerens navn og værdi uden at overskrive eventuelle andre værdier med samme navn.
                connection.addRequestProperty(header.getName(), header.getValue());
            }

            // Send kun en Cookie-header, hvis testen har angivet cookies, fx sessionscookien.
            if (!request.getCookies().asList().isEmpty()) {
                // Saml cookies som "navn=værdi; navn2=værdi2", så serveren kan genkende sessionen.
                connection.setRequestProperty("Cookie", request.getCookies().asList().stream()
                        .map(cookie -> cookie.getName() + "=" + cookie.getValue()).collect(Collectors.joining("; ")));
            }

            // Udfør HTTP-kaldet, og hent serverens statuskode, fx 200 eller 403.
            int status = connection.getResponseCode();

            // Saml svarheaders i REST Assureds Header-format til testens efterfølgende kontroller.
            var headers = new ArrayList<Header>();

            // En header kan have flere værdier, som alle skal med i svaret.
            connection.getHeaderFields().forEach((name, values) -> {

                // Spring null-navnet over: det repræsenterer HTTP-statuslinjen, ikke en almindelig header.
                if (name != null) values.forEach(value -> headers.add(new Header(name, value)));
            });

            // Brug en tom svartekst, hvis serveren ikke sender en body.
            String body = "";

            // Læs fejlstrømmen ved HTTP 400 og derover; ellers læses den almindelige svarstrøm.
            var input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();

            // Fejlsvar kan mangle en strøm, så kontrollér den før læsning.
            if (input != null) {

                // try-with-resources lukker strømmen automatisk, også hvis læsningen fejler.
                try (input) {

                    // Kontrollér, om serveren angiver, at svaret er en SSE-strøm.
                    if (connection.getContentType() != null
                            && connection.getContentType().startsWith("text/event-stream")) {

                        // Afkod som UTF-8, og læs kun første data-event, så testen ikke venter på, at SSE-strømmen slutter.
                        body = readFirstEvent(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)));

                    } else {

                        // Et eventuelt fejlsvar vises uændret, så testens statuskontrol kan forklare fejlen.
                        body = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                    }
                }
            }
            // Byg et REST Assured-svar med serverens statuskode og statuslinje (headerfelt 0).
            return new ResponseBuilder().setStatusCode(status).setStatusLine(connection.getHeaderField(0))

                    // Bevar serverens headers og indholdstype, så testen kan kontrollere dem.
                    .setHeaders(new Headers(headers)).setContentType(connection.getContentType())

                    // Tilføj den læste svartekst, og returnér det færdige svar til testen.
                    .setBody(body).build();

        } catch (java.io.IOException error) {
            // Giv testen en forklarende fejlbesked, og bevar den oprindelige IO-fejl som årsag.
            throw new IllegalStateException("Kunne ikke læse SSE-svaret. Er Main startet?", error);

        } finally {
            // Frigiv forbindelsen, uanset om læsningen lykkedes eller fejlede.
            if (connection != null) connection.disconnect();
        }
    }

    // Læs frem til den første SSE-event med et data-felt, og returnér dens rå tekst.
    private String readFirstEvent(BufferedReader reader) throws java.io.IOException {

        // Saml linjerne fra den aktuelle event.
        StringBuilder event = new StringBuilder();

        // Indeholder den senest læste linje.
        String line;

        // Læs én linje ad gangen, indtil strømmen slutter (readLine returnerer null).
        while ((line = reader.readLine()) != null) {

            // En tom linje markerer slutningen på en SSE-event.
            if (line.isEmpty()) {

                // Returnér eventens tekst, hvis mindst én af linjerne starter med "data:".
                if (event.toString().lines().anyMatch(value -> value.startsWith("data:"))) return event.toString();

                // Nulstil bufferen, hvis blokken kun indeholdt kommentarer eller andre felter uden data.
                event.setLength(0); // Keep-alive-kommentarer er ikke data-events.
                
            } else {
                // Gem linjen med et linjeskift, så eventens tekst kan kontrolleres i testen.
                event.append(line).append('\n');
            }
        }
        // Lad testen fejle, hvis strømmen slutter, før en komplet data-event er modtaget.
        throw new EOFException("Forbindelsen blev lukket uden en SSE-event");
    }
}

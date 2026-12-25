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

// SSE slutter ikke som et normalt REST-svar. Denne testtransport læser kun første data-event.
// Den sender et rigtigt HTTP-kald og bevarer serverens status, headere og eventtekst.
// Der bruges ingen mocks, og kun testens egen forbindelse lukkes.
public final class FirstSseEventFilter implements Filter {
    @Override
    public Response filter(FilterableRequestSpecification request,
                           FilterableResponseSpecification response, FilterContext context) {
        if (!"GET".equals(request.getMethod())) throw new IllegalArgumentException("SSE kræver GET");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(request.getURI()).toURL().openConnection();
            connection.setRequestMethod(request.getMethod());
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            for (Header header : request.getHeaders()) {
                connection.addRequestProperty(header.getName(), header.getValue());
            }
            if (!request.getCookies().asList().isEmpty()) {
                connection.setRequestProperty("Cookie", request.getCookies().asList().stream()
                        .map(cookie -> cookie.getName() + "=" + cookie.getValue()).collect(Collectors.joining("; ")));
            }

            int status = connection.getResponseCode();
            var headers = new ArrayList<Header>();
            connection.getHeaderFields().forEach((name, values) -> {
                if (name != null) values.forEach(value -> headers.add(new Header(name, value)));
            });
            String body = "";
            var input = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (input != null) {
                try (input) {
                    if (connection.getContentType() != null
                            && connection.getContentType().startsWith("text/event-stream")) {
                        body = readFirstEvent(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)));
                    } else {
                        // Et eventuelt fejlsvar vises uændret, så testens statuskontrol kan forklare fejlen.
                        body = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                    }
                }
            }
            return new ResponseBuilder().setStatusCode(status).setStatusLine(connection.getHeaderField(0))
                    .setHeaders(new Headers(headers)).setContentType(connection.getContentType())
                    .setBody(body).build();
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Kunne ikke læse SSE-svaret. Er Main startet?", error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readFirstEvent(BufferedReader reader) throws java.io.IOException {
        StringBuilder event = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                if (event.toString().lines().anyMatch(value -> value.startsWith("data:"))) return event.toString();
                event.setLength(0); // Keep-alive-kommentarer er ikke data-events.
            } else {
                event.append(line).append('\n');
            }
        }
        throw new EOFException("Forbindelsen blev lukket uden en SSE-event");
    }
}

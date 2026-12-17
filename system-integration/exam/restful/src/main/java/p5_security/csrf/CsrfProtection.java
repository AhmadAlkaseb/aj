package p5_security.csrf;

import io.javalin.Javalin;
import io.javalin.http.ForbiddenResponse;
import p5_security.authentication.AuthSettings;
import java.net.URI;
import java.util.Set;

public final class CsrfProtection {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private CsrfProtection() { }

    public static void register(Javalin app) {
        app.before(ctx -> {
            // CSRF-kontrol gælder ændrende requests samt starten af login, som opretter login-state.
            // Callbackets GET skal kunne komme fra Keycloak; dér kontrollerer AuthController state.
            boolean sensitive = WRITE_METHODS.contains(ctx.method().name())
                    || ctx.path().equals("/api/v1/auth/authorize");
            if (sensitive) {
                // Origin angiver afsenderens protokol, hostname og eventuelle port.
                // Hvis headeren er med, skal den matche vores konfigurerede API-origin.
                String origin = ctx.header("Origin");
                // Sec-Fetch-Site er browserens oplysning om, hvor requestet kommer fra.
                // En fremmed Origin eller værdien cross-site giver 403 Forbidden.
                // Klienter uden disse headers skal stadig opfylde kravene til JWT eller OAuth-state.
                if ((origin != null && !origin.equals(apiOrigin()))
                        || "cross-site".equals(ctx.header("Sec-Fetch-Site"))) {
                    throw new ForbiddenResponse("Request fra en fremmed side er ikke tilladt");
                }
            }
        });
    }

    private static String apiOrigin() {
        // Udleder fx http://localhost:7070 fra API_URL. En eventuel sti udelades.
        // Vi bruger vores egen konfiguration frem for at stole på requestets Host-header.
        URI uri = URI.create(AuthSettings.API_URL);
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }
}

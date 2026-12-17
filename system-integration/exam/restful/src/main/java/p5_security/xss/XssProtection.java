package p5_security.xss;

import io.javalin.Javalin;
import java.security.SecureRandom;
import java.util.Base64;

public final class XssProtection {
    // En ny nonce markerer de scripts, som vores egen login-side må køre.
    private static final SecureRandom RANDOM = new SecureRandom();

    private XssProtection() { }

    public static void register(Javalin app) {
        app.before(ctx -> {
            // JSON-dokumenter må ikke køre scripts.
            ctx.header("Content-Security-Policy", "default-src 'none'");
            // Browseren må ikke gætte en anden indholdstype end den angivne.
            ctx.header("X-Content-Type-Options", "nosniff");
        });
    }

    // Kun vores HTML-login-sider behøver scripts og den længere CSP.
    public static void allowLoginScripts(io.javalin.http.Context ctx) {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        // Nonce er en tilfældig værdi, der markerer sidens egne scripts som tilladte.
        String nonce = Base64.getEncoder().encodeToString(bytes);
        ctx.attribute("cspNonce", nonce);
        ctx.header("Content-Security-Policy", "default-src 'none'; script-src 'nonce-" + nonce
                + "'; connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'");
    }

    public static String escapeHtml(String value) {
        // Erstatter HTML-specialtegn, før input sættes ind i en HTML-attribut.
        // Fx bliver et citattegn til &quot;, så input ikke kan bryde ud af value="..." (XSS).
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace(String.valueOf((char) 34), "&quot;")
                .replace("'", "&#x27;");
    }

}

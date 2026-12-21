package p5_security.csrf;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ConcurrentHashMap;

// Forbinder HTTP-sessionerne med vores tilpassede kontrol af gRPC-metadata.
// En session er anonym: alle kan hente den, så den identificerer ikke en bruger.
public final class CsrfSessionRegistry implements HttpSessionListener {
    private static final String TOKEN_ATTRIBUTE = CsrfSessionRegistry.class.getName() + ".token";
    private final ConcurrentHashMap<String, HttpSession> sessions = new ConcurrentHashMap<>();

    public void register(HttpSession session, String token) {
        session.setAttribute(TOKEN_ATTRIBUTE, token);
        sessions.put(session.getId(), session);
    }

    public boolean isValid(String sessionId, String token) {
        if (sessionId == null || token == null) return false;
        HttpSession session = sessions.get(sessionId);
        if (session == null) return false;
        try {
            // gRPC-kald forlænger ikke HTTP-sessionens levetid.
            int timeout = session.getMaxInactiveInterval();
            if (timeout > 0 && System.currentTimeMillis() - session.getLastAccessedTime() >= timeout * 1000L) {
                sessions.remove(sessionId, session);
                return false;
            }
            String expected = (String) session.getAttribute(TOKEN_ATTRIBUTE);
            return expected != null && MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        } catch (IllegalStateException expired) {
            sessions.remove(sessionId, session);
            return false;
        }
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        sessions.remove(event.getSession().getId());
    }
}

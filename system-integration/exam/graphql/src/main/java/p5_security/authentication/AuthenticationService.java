package p5_security.authentication;

import p1_persistence.model.AppUser;
import p1_persistence.model.AuthToken;
import p2_dao.AppUserRepository;
import p2_dao.AuthTokenRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class AuthenticationService {
    private final AppUserRepository users;
    private final AuthTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthenticationService(AppUserRepository users, AuthTokenRepository tokens, PasswordEncoder passwords) {
        this.users = users;
        this.tokens = tokens;
        this.passwords = passwords;
        // Bruges til at udføre et passwordtjek, selv når brugernavnet ikke findes.
        this.dummyHash = passwords.encode("dummy-password-for-timing");
    }

    public String login(String username, String password) {
        // Afvis for lange loginoplysninger, før databasen og passwordtjekket bruges.
        if (username.length() > 50 || password.length() > 72) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        // Slå brugeren op. Optional er tom, hvis brugernavnet ikke findes.
        Optional<AppUser> user = users.findByUsername(username);

        // PasswordEncoder kontrollerer passwordet mod den gemte BCrypt-hash.
        // Brug dummyHash ved ukendt bruger for at mindske forskellen i svartid.
        boolean matches = passwords.matches(password, user.map(AppUser::getPasswordHash).orElse(dummyHash));

        // Samme fejlbesked bruges ved ukendt bruger og forkert password.
        if (user.isEmpty() || !matches) throw new IllegalArgumentException("Invalid credentials");

        // Opret et tilfældigt token med SecureRandom.
        byte[] bytes = new byte[32];

        random.nextBytes(bytes);

        // Base64 gør de tilfældige bytes til tekst, der kan sendes som bearer-token.
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        // Gem kun tokenets hash sammen med brugerens id og en udløbstid på én time.
        tokens.save(new AuthToken(hash(token), user.get().getId(), Instant.now().plus(1, ChronoUnit.HOURS)));
        
        // Klienten får selve tokenet og sender det med ved efterfølgende kald.
        return token;
    }

    public Optional<AppUser> authenticate(String token) {
        // Find tokenets hash, kontrollér udløbstiden, og hent den tilknyttede bruger.
        // Returnerer en tom Optional, hvis tokenet eller brugeren mangler, eller tokenet er udløbet.
        return tokens.findByTokenHash(hash(token))
                .filter(stored -> stored.getExpiresAt().isAfter(Instant.now()))
                .flatMap(stored -> users.findById(stored.getUserId()));
    }

    // Slet tokenet ved logout. Transaktionen sikrer, at sletningen udføres samlet.
    // Returnerer true, hvis et token blev slettet.
    @Transactional
    public boolean logout(String token) { return tokens.deleteByTokenHash(hash(token)) > 0; }
    
    // Beregn tokenets SHA-256-hash som hexadecimal tekst til lagring og opslag.
    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}

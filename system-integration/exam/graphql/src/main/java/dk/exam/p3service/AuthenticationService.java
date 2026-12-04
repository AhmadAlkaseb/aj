package dk.exam.p3service;

import dk.exam.p1model.AppUser;
import dk.exam.p1model.AuthToken;
import dk.exam.p2repository.AppUserRepository;
import dk.exam.p2repository.AuthTokenRepository;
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
        this.dummyHash = passwords.encode("dummy-password-for-timing");
    }

    public String login(String username, String password) {
        if (username.length() > 50 || password.length() > 72) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        Optional<AppUser> user = users.findByUsername(username);
        boolean matches = passwords.matches(password, user.map(AppUser::getPasswordHash).orElse(dummyHash));
        if (user.isEmpty() || !matches) throw new IllegalArgumentException("Invalid credentials");
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new AuthToken(hash(token), user.get().getId(), Instant.now().plus(1, ChronoUnit.HOURS)));
        return token;
    }

    public Optional<AppUser> authenticate(String token) {
        return tokens.findByTokenHash(hash(token))
                .filter(stored -> stored.getExpiresAt().isAfter(Instant.now()))
                .flatMap(stored -> users.findById(stored.getUserId()));
    }

    @Transactional
    public boolean logout(String token) { return tokens.deleteByTokenHash(hash(token)) > 0; }
    
    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}

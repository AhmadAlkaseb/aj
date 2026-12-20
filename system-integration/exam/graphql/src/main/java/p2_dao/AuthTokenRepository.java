package p2_dao;

import p1_persistence.model.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Integer> {
    // Spring Data JPA genererer forespørgslen og binder tokenHash som parameter,
    // så input behandles som data og beskytter mod SQL-injection.
    // Finder tokenet ud fra dets hash. Returnerer en tom Optional, hvis det ikke findes.
    java.util.Optional<AuthToken> findByTokenHash(String tokenHash);

    // Sletter tokens med den angivne hash, fx ved logout. tokenHash bindes som parameter.
    // Returnerer antallet af slettede tokens: 0 betyder, at ingen blev fundet.
    int deleteByTokenHash(String tokenHash);
}

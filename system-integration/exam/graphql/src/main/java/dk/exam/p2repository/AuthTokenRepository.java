package dk.exam.p2repository;

import dk.exam.p1model.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Integer> {
    java.util.Optional<AuthToken> findByTokenHash(String tokenHash);
    int deleteByTokenHash(String tokenHash);
}

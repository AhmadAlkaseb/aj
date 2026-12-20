package p2_dao;

import p1_persistence.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Integer> {
    // Spring Data JPA genererer forespørgslen og binder username som parameter,
    // så input behandles som data og beskytter mod SQL-injection.
    // Returnerer en tom Optional, hvis brugeren ikke findes.
    java.util.Optional<AppUser> findByUsername(String username);
}

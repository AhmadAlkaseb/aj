package dk.exam.p2repository;

import dk.exam.p1model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Integer> {
    java.util.Optional<AppUser> findByUsername(String username);
}

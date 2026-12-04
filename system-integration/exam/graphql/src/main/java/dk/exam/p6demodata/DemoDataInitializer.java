package dk.exam.p6demodata;

import dk.exam.p1model.AppUser;
import dk.exam.p2repository.AppUserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DemoDataInitializer implements CommandLineRunner {
    // Login til den lokale eksamensdemo.
    private static final String DEMO_USERNAME = "student";
    private static final String DEMO_PASSWORD = "ExamPassword123!";

    private final AppUserRepository users;
    private final PasswordEncoder passwords;

    public DemoDataInitializer(AppUserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    public void run(String... args) {
        // Opret kun brugeren, hvis den ikke findes. Eksisterende passwords ændres ikke.
        if (users.findByUsername(DEMO_USERNAME).isEmpty()) {
            String passwordHash = passwords.encode(DEMO_PASSWORD);
            AppUser demoUser = new AppUser(DEMO_USERNAME, passwordHash);
            users.save(demoUser);
        }
    }
}

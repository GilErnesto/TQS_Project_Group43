package pt.ua.tqs.penedomove.account;

import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class AdminSeeder implements ApplicationRunner {

    private final AccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    AdminSeeder(
            AccountRepository repository,
            PasswordEncoder passwordEncoder,
            @Value("${penedomove.admin.email:}") String email,
            @Value("${penedomove.admin.password:}") String password) {
        this.repository= repository;
        this.passwordEncoder= passwordEncoder;
        this.email= email;
        this.password= password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        repository.add(new Account(
                UUID.randomUUID().toString(),
                "Administrator",
                email.trim().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(password),
                Role.ADMIN,
                null,
                AccountStatus.ACTIVE));
    }
}

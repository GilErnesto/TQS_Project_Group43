package pt.ua.tqs.penedomove.account;

import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
class AdminSeeder implements ApplicationRunner {

    private static final Logger LOG= LoggerFactory.getLogger(AdminSeeder.class);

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
            LOG.warn("No admin account configured: set PENEDOMOVE_ADMIN_EMAIL and PENEDOMOVE_ADMIN_PASSWORD");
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

package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootTest
@Transactional
class AdminSeederIT {

    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);
    @Autowired
    private AccountRepository repository;

    @Test
    void configuredAdminIsCreatedWithHashedPassword() throws Exception {
        new AdminSeeder(repository, encoder, "seeded-admin@example.com", "admin").run(null);

        var admin= repository.findByEmail("seeded-admin@example.com").orElseThrow();
        assertThat(admin.role()).isEqualTo(Role.ADMIN);
        assertThat(admin.passwordHash()).isNotEqualTo("admin");
        assertThat(encoder.matches("admin", admin.passwordHash())).isTrue();
    }

    @Test
    void blankEmailOrPasswordCreatesNoAdmin() throws Exception {
        new AdminSeeder(repository, encoder, "", "admin").run(null);
        new AdminSeeder(repository, encoder, "seeded-admin@example.com", "").run(null);

        assertThat(repository.findByEmail("seeded-admin@example.com")).isEmpty();
    }

    @Test
    void existingAccountWithThatEmailIsLeftUntouched() throws Exception {
        var existing= new Account(Fixtures.uuid(), "Emma", "seeded-admin@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE);
        repository.add(existing);

        new AdminSeeder(repository, encoder, "seeded-admin@example.com", "admin").run(null);

        assertThat(repository.findByEmail("seeded-admin@example.com")).contains(existing);
    }
}

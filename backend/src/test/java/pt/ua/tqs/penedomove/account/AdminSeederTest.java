package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AdminSeederTest {

    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);
    private final InMemoryAccountRepository repository= new InMemoryAccountRepository();

    @Test
    void configuredAdminIsCreatedWithHashedPassword() throws Exception {
        new AdminSeeder(repository, encoder, "admin", "admin").run(null);

        var admin= repository.findByEmail("admin").orElseThrow();
        assertThat(admin.role()).isEqualTo(Role.ADMIN);
        assertThat(admin.passwordHash()).isNotEqualTo("admin");
        assertThat(encoder.matches("admin", admin.passwordHash())).isTrue();
    }

    @Test
    void blankEmailOrPasswordCreatesNoAdmin() throws Exception {
        new AdminSeeder(repository, encoder, "", "admin").run(null);
        new AdminSeeder(repository, encoder, "admin", "").run(null);

        assertThat(repository.findByEmail("admin")).isEmpty();
    }

    @Test
    void existingAccountWithThatEmailIsLeftUntouched() throws Exception {
        var existing= new Account("1", "Emma", "admin", "hash", Role.USER, null, AccountStatus.ACTIVE);
        repository.add(existing);

        new AdminSeeder(repository, encoder, "admin", "admin").run(null);

        assertThat(repository.findByEmail("admin")).contains(existing);
    }
}

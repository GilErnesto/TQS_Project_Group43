package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class RegistrationServiceTest {

    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);

    private InMemoryAccountRepository repository;
    private RegistrationService service;

    @BeforeEach
    void setUp() {
        repository= new InMemoryAccountRepository();
        service= new RegistrationService(repository, encoder, 8);
    }

    @Test
    void registeredAccountHasUserRoleAndHashedPassword() {
        var account= service.register("Emma Clarke", "emma@example.com", "correct-horse");

        assertThat(account.id()).isNotBlank();
        assertThat(account.name()).isEqualTo("Emma Clarke");
        assertThat(account.email()).isEqualTo("emma@example.com");
        assertThat(account.role()).isEqualTo(Role.USER);
        assertThat(account.passwordHash()).isNotEqualTo("correct-horse");
        assertThat(encoder.matches("correct-horse", account.passwordHash())).isTrue();
        assertThat(repository.findByEmail("emma@example.com")).contains(account);
    }

    @Test
    void selfRegisteredAccountBelongsToNoOrganisation() {
        assertThat(service.register("Emma", "emma@example.com", "correct-horse").clientId()).isNull();
    }

    @Test
    void emailIsStoredTrimmedAndLowercase() {
        var account= service.register("Emma", "  Emma@Example.COM ", "correct-horse");

        assertThat(account.email()).isEqualTo("emma@example.com");
    }

    @Test
    void passwordWithExactlyTheMinimumLengthIsAccepted() {
        assertThat(service.register("Emma", "emma@example.com", "12345678")).isNotNull();
    }

    @Test
    void passwordShorterThanTheMinimumIsRefusedAndNothingIsSaved() {
        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "1234567"))
                .isInstanceOf(WeakPasswordException.class)
                .hasMessageContaining("8");

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
    }

    @Test
    void alreadyRegisteredEmailIsRefusedEvenWithDifferentCase() {
        var first= service.register("Emma", "emma@example.com", "correct-horse");

        assertThatThrownBy(() -> service.register("Other", "EMMA@example.com", "another-password"))
                .isInstanceOf(EmailAlreadyRegisteredException.class)
                .hasMessageContaining("already registered");

        assertThat(repository.findByEmail("emma@example.com")).contains(first);
    }

    @Test
    void eachAccountGetsItsOwnId() {
        var first= service.register("Emma", "emma@example.com", "correct-horse");
        var second= service.register("Rui", "rui@example.com", "correct-horse");

        assertThat(first.id()).isNotEqualTo(second.id());
    }
}

package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import org.mockito.Mockito;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.UnknownClientException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootTest
@Transactional
class RegistrationServiceIT {

    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);

    @Autowired
    private AccountRepository repository;
    private RegistrationService service;
    private ResidentService residents;

    @BeforeEach
    void setUp() {
        residents= Mockito.mock(ResidentService.class);
        service= new RegistrationService(repository, encoder, residents, 8);
    }

    @Test
    void registeredAccountHasUserRoleAndHashedPassword() {
        var account= service.register("Emma Clarke", "emma@example.com", "correct-horse", null);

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
        assertThat(service.register("Emma", "emma@example.com", "correct-horse", null).clientId()).isNull();
    }

    @Test
    void emailIsStoredTrimmedAndLowercase() {
        var account= service.register("Emma", "  Emma@Example.COM ", "correct-horse", null);

        assertThat(account.email()).isEqualTo("emma@example.com");
    }

    @Test
    void passwordWithExactlyTheMinimumLengthIsAccepted() {
        assertThat(service.register("Emma", "emma@example.com", "12345678", null)).isNotNull();
    }

    @Test
    void passwordShorterThanTheMinimumIsRefusedAndNothingIsSaved() {
        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "1234567", null))
                .isInstanceOf(WeakPasswordException.class)
                .hasMessageContaining("8");

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
    }

    @Test
    void alreadyRegisteredEmailIsRefusedEvenWithDifferentCase() {
        var first= service.register("Emma", "emma@example.com", "correct-horse", null);

        assertThatThrownBy(() -> service.register("Other", "EMMA@example.com", "another-password", null))
                .isInstanceOf(EmailAlreadyRegisteredException.class)
                .hasMessageContaining("already registered");

        assertThat(repository.findByEmail("emma@example.com")).contains(first);
    }

    @Test
    void eachAccountGetsItsOwnId() {
        var first= service.register("Emma", "emma@example.com", "correct-horse", null);
        var second= service.register("Rui", "rui@example.com", "correct-horse", null);

        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void withoutAClientNoResidentRequestIsMade() {
        service.register("Emma", "emma@example.com", "correct-horse", null);

        verifyNoInteractions(residents);
    }

    @Test
    void withAClientTheAccountIsCreatedAndAResidentRequestIsMade() {
        var account= service.register("Emma", "emma@example.com", "correct-horse", Fixtures.DEMO_CLIENT);

        verify(residents).requireClient(Fixtures.DEMO_CLIENT);
        verify(residents).request(account.id(), Fixtures.DEMO_CLIENT);
    }

    @Test
    void unknownClientRefusesTheRegistrationAndCreatesNoAccount() {
        willThrow(new UnknownClientException("zzz")).given(residents).requireClient("zzz");

        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "correct-horse", "zzz"))
                .isInstanceOf(UnknownClientException.class);

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
        verify(residents, never()).request(any(), any());
    }

    @Test
    void duplicateEmailMakesNoResidentRequest() {
        service.register("Emma", "emma@example.com", "correct-horse", null);

        assertThatThrownBy(() -> service.register("Other", "emma@example.com", "correct-horse", Fixtures.DEMO_CLIENT))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(residents, never()).request(any(), any());
    }
}

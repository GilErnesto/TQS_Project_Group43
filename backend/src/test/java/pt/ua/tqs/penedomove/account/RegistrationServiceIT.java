package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootTest
@Transactional
class RegistrationServiceIT {

    private static final Instant TERMS_AT= Instant.parse("2026-12-01T10:00:00Z");
    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);

    @Autowired
    private AccountRepository repository;
    private RegistrationService service;
    private ResidentService residents;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void setUp() {
        residents= Mockito.mock(ResidentService.class);
        service= new RegistrationService(repository, encoder, residents, 8, Clock.fixed(TERMS_AT, ZoneOffset.UTC));
    }

    @Test
    void registrationStoresWhenTheTermsWereAccepted() {
        // Testa: que o registo grava o instante em que os termos foram aceites.
        // Como: regista "emma@example.com" com relógio fixo em 2026-12-01T10:00Z e lê terms_accepted_at com JdbcClient.
        // Espera: terms_accepted_at igual a 2026-12-01T10:00Z.
        service.register("Emma", "emma@example.com", "correct-horse", null);

        var acceptedAt= jdbc.sql("SELECT terms_accepted_at FROM account WHERE email = ?")
                .param("emma@example.com").query(OffsetDateTime.class).single();
        assertThat(acceptedAt.toInstant()).isEqualTo(TERMS_AT);
    }

    @Test
    void passwordLongerThan72BytesIsRefusedAndNothingIsSaved() {
        // Testa: que uma password com mais de 72 bytes é recusada e nada é gravado.
        // Como: tenta registar com 73 letras "a" e confirma que o email não existe no repositório.
        // Espera: PasswordTooLongException com a mensagem "The password must have at most 72 bytes" e nenhuma conta gravada.
        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "a".repeat(73), null))
                .isInstanceOf(PasswordTooLongException.class)
                .hasMessage("The password must have at most 72 bytes");

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
    }

    @Test
    void passwordOfExactly72BytesIsAccepted() {
        // Testa: que uma password com exatamente 72 bytes é aceite.
        // Como: regista uma conta com 72 letras "a".
        // Espera: a conta devolvida não é nula.
        assertThat(service.register("Emma", "emma@example.com", "a".repeat(72), null)).isNotNull();
    }

    @Test
    void theLimitCountsBytesNotCharacters() {
        // Testa: que o limite de 72 conta bytes UTF-8 e não caracteres.
        // Como: regista uma password com 37 letras "é" (37 caracteres, 74 bytes).
        // Espera: PasswordTooLongException e nenhuma conta gravada.
        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "é".repeat(37), null))
                .isInstanceOf(PasswordTooLongException.class);

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
    }

    @Test
    void registeredAccountHasUserRoleAndHashedPassword() {
        // Testa: que o registo cria uma conta USER com a password guardada como hash e encontrável por email.
        // Como: regista "Emma Clarke" com emma@example.com e password "correct-horse", sem cliente.
        // Espera: nome, email e papel USER corretos, hash diferente da password e a conta gravada no repositório.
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
        // Testa: que uma conta criada por autoregisto não pertence a nenhuma organização.
        // Como: regista "Emma" sem cliente e lê o clientId da conta devolvida.
        // Espera: clientId nulo.
        assertThat(service.register("Emma", "emma@example.com", "correct-horse", null).clientId()).isNull();
    }

    @Test
    void emailIsStoredTrimmedAndLowercase() {
        // Testa: que o email é guardado sem espaços à volta e em minúsculas.
        // Como: regista uma conta com o email "  Emma@Example.COM ".
        // Espera: o email devolvido é "emma@example.com".
        var account= service.register("Emma", "  Emma@Example.COM ", "correct-horse", null);

        assertThat(account.email()).isEqualTo("emma@example.com");
    }

    @Test
    void passwordWithExactlyTheMinimumLengthIsAccepted() {
        // Testa: que uma password com exatamente o mínimo de 8 caracteres é aceite.
        // Como: regista uma conta com a password "12345678".
        // Espera: a conta devolvida não é nula.
        assertThat(service.register("Emma", "emma@example.com", "12345678", null)).isNotNull();
    }

    @Test
    void passwordShorterThanTheMinimumIsRefusedAndNothingIsSaved() {
        // Testa: que uma password com 7 caracteres é recusada e nada é gravado.
        // Como: tenta registar com a password "1234567" e confirma que o email não existe no repositório.
        // Espera: WeakPasswordException com mensagem a conter "8" e nenhuma conta gravada.
        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "1234567", null))
                .isInstanceOf(WeakPasswordException.class)
                .hasMessageContaining("8");

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
    }

    @Test
    void alreadyRegisteredEmailIsRefusedEvenWithDifferentCase() {
        // Testa: que um email já registado é recusado mesmo com maiúsculas diferentes.
        // Como: regista emma@example.com e depois tenta EMMA@example.com com outro nome e outra password.
        // Espera: EmailAlreadyRegisteredException com "already registered" na mensagem e a conta original mantida.
        var first= service.register("Emma", "emma@example.com", "correct-horse", null);

        assertThatThrownBy(() -> service.register("Other", "EMMA@example.com", "another-password", null))
                .isInstanceOf(EmailAlreadyRegisteredException.class)
                .hasMessageContaining("already registered");

        assertThat(repository.findByEmail("emma@example.com")).contains(first);
    }

    @Test
    void eachAccountGetsItsOwnId() {
        // Testa: que cada conta registada recebe um id distinto.
        // Como: regista duas contas com emails diferentes, emma@example.com e rui@example.com, e compara os ids.
        // Espera: os dois ids são diferentes.
        var first= service.register("Emma", "emma@example.com", "correct-horse", null);
        var second= service.register("Rui", "rui@example.com", "correct-horse", null);

        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void withoutAClientNoResidentRequestIsMade() {
        // Testa: que sem cliente não é feito nenhum pedido de residente.
        // Como: regista uma conta sem clientId, com o ResidentService mockado.
        // Espera: o mock ResidentService não tem nenhuma interação.
        service.register("Emma", "emma@example.com", "correct-horse", null);

        verifyNoInteractions(residents);
    }

    @Test
    void withAClientTheAccountIsCreatedAndAResidentRequestIsMade() {
        // Testa: que com cliente se valida o cliente e se cria um pedido de residente para a nova conta.
        // Como: regista Emma com DEMO_CLIENT e verifica as chamadas requireClient e request no mock.
        // Espera: requireClient(DEMO_CLIENT) e request(id da conta, DEMO_CLIENT) são chamados.
        var account= service.register("Emma", "emma@example.com", "correct-horse", Fixtures.DEMO_CLIENT);

        verify(residents).requireClient(Fixtures.DEMO_CLIENT);
        verify(residents).request(account.id(), Fixtures.DEMO_CLIENT);
    }

    @Test
    void unknownClientRefusesTheRegistrationAndCreatesNoAccount() {
        // Testa: que um cliente desconhecido recusa o registo e não cria conta.
        // Como: configura o mock para lançar UnknownClientException com "zzz" e tenta registar com esse cliente.
        // Espera: UnknownClientException, nenhuma conta gravada e request nunca chamado.
        willThrow(new UnknownClientException("zzz")).given(residents).requireClient("zzz");

        assertThatThrownBy(() -> service.register("Emma", "emma@example.com", "correct-horse", "zzz"))
                .isInstanceOf(UnknownClientException.class);

        assertThat(repository.findByEmail("emma@example.com")).isEmpty();
        verify(residents, never()).request(any(), any());
    }

    @Test
    void duplicateEmailMakesNoResidentRequest() {
        // Testa: que um email duplicado não gera pedido de residente, mesmo com cliente indicado.
        // Como: regista emma@example.com sem cliente e depois tenta o mesmo email com DEMO_CLIENT.
        // Espera: EmailAlreadyRegisteredException e request nunca chamado.
        service.register("Emma", "emma@example.com", "correct-horse", null);

        assertThatThrownBy(() -> service.register("Other", "emma@example.com", "correct-horse", Fixtures.DEMO_CLIENT))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(residents, never()).request(any(), any());
    }
}

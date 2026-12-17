package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.mockito.Mockito;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import pt.ua.tqs.penedomove.mail.SimulatedEmailSender;
import pt.ua.tqs.penedomove.resident.ResidentService;

@SpringBootTest
@Transactional
class PasswordSetupServiceIT {

    private final BCryptPasswordEncoder encoder= new BCryptPasswordEncoder(4);
    private final MutableClock clock= new MutableClock(Instant.parse("2026-11-29T10:00:00Z"));

    @Autowired
    private AccountRepository accounts;
    @Autowired
    private PasswordSetupTokenRepository tokens;

    private AccountAdministrationService administration;
    private PasswordSetupService service;
    private SimulatedEmailSender mailer;
    private Account account;
    private String token;

    @BeforeEach
    void setUp() {
        mailer= new SimulatedEmailSender();
        administration= new AccountAdministrationService(
                accounts, tokens, mailer, Mockito.mock(ResidentService.class), clock, "http://app.test",
                Duration.ofHours(24));
        service= new PasswordSetupService(accounts, tokens, encoder, clock, 8);
        account= administration.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);
        token= MutableClock.tokenIn(mailer.sent().get(0));
    }

    @Test
    void validTokenShowsWhoIsSettingThePassword() {
        // Testa: que um token válido devolve o nome e o email de quem vai definir a password.
        // Como: usa o token do email enviado ao técnico criado no setUp e pede info com esse token.
        // Espera: PasswordSetupInfo com o nome "Sofia" e o email "sofia@example.com".
        assertThat(service.info(token)).isEqualTo(new PasswordSetupInfo("Sofia", "sofia@example.com"));
    }

    @Test
    void unknownTokenIsNotFound() {
        // Testa: que um token desconhecido é recusado em info e em setPassword.
        // Como: chama info e setPassword com o token "nope", que não corresponde a nenhum token gravado.
        // Espera: PasswordSetupTokenNotFoundException nas duas chamadas.
        assertThatThrownBy(() -> service.info("nope")).isInstanceOf(PasswordSetupTokenNotFoundException.class);
        assertThatThrownBy(() -> service.setPassword("nope", "correct-horse"))
                .isInstanceOf(PasswordSetupTokenNotFoundException.class);
    }

    @Test
    void tokenIsValidUntilTwentyFourHoursAndExpiredAfter() {
        // Testa: que o token vale até às 24 horas e expira logo a seguir.
        // Como: avança o relógio fixo 24 horas e pede info; depois avança 1 segundo e pede info e setPassword.
        // Espera: às 24 horas info devolve o email; a seguir, PasswordSetupTokenExpiredException em info e setPassword.
        clock.advance(Duration.ofHours(24));
        assertThat(service.info(token).email()).isEqualTo("sofia@example.com");

        clock.advance(Duration.ofSeconds(1));
        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.setPassword(token, "correct-horse"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
    }

    @Test
    void settingThePasswordActivatesTheAccountWithAHashedPassword() {
        // Testa: que definir a password ativa a conta e guarda a password como hash.
        // Como: chama setPassword com "correct-horse" e lê a conta do repositório.
        // Espera: estado ACTIVE, hash diferente da password, encoder confirma a password e papel TECHNICIAN mantido.
        service.setPassword(token, "correct-horse");

        var updated= accounts.findById(account.id()).orElseThrow();
        assertThat(updated.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(updated.passwordHash()).isNotEqualTo("correct-horse");
        assertThat(encoder.matches("correct-horse", updated.passwordHash())).isTrue();
        assertThat(updated.role()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    void tokenWorksOnlyOnce() {
        // Testa: que um token só pode ser usado uma vez para definir a password.
        // Como: define a password "correct-horse" e depois tenta de novo com "another-password" e pede info.
        // Espera: PasswordSetupTokenExpiredException nas tentativas seguintes e a password continua "correct-horse".
        service.setPassword(token, "correct-horse");

        assertThatThrownBy(() -> service.setPassword(token, "another-password"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThat(encoder.matches("correct-horse", accounts.findById(account.id()).orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void shortPasswordIsRefusedAndTheTokenStaysUsable() {
        // Testa: que uma password curta é recusada e o token continua válido para uma tentativa correta.
        // Como: tenta definir "1234567", confirma o estado pendente e depois define "12345678".
        // Espera: WeakPasswordException na primeira tentativa, estado PENDING_PASSWORD e depois ACTIVE.
        assertThatThrownBy(() -> service.setPassword(token, "1234567")).isInstanceOf(WeakPasswordException.class);

        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
        service.setPassword(token, "12345678");
        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void passwordLongerThan72BytesIsRefusedAndTheTokenStaysUsable() {
        // Testa: que uma password com mais de 72 bytes é recusada e o token continua válido.
        // Como: tenta definir uma password de 73 letras "a", confirma o estado pendente e depois define "12345678".
        // Espera: PasswordTooLongException na primeira tentativa, estado PENDING_PASSWORD e depois ACTIVE.
        assertThatThrownBy(() -> service.setPassword(token, "a".repeat(73))).isInstanceOf(PasswordTooLongException.class);

        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
        service.setPassword(token, "12345678");
        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void aDeactivatedAccountCanNoLongerUseItsToken() {
        // Testa: que um token deixa de funcionar quando a conta é desativada.
        // Como: desativa a conta pela administração e depois pede info e setPassword com o token.
        // Espera: PasswordSetupTokenExpiredException nas duas chamadas e estado DEACTIVATED na conta.
        administration.deactivate(account.id(), "admin");

        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.setPassword(token, "correct-horse"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.DEACTIVATED);
    }
}

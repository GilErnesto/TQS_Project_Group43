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
        assertThat(service.info(token)).isEqualTo(new PasswordSetupInfo("Sofia", "sofia@example.com"));
    }

    @Test
    void unknownTokenIsNotFound() {
        assertThatThrownBy(() -> service.info("nope")).isInstanceOf(PasswordSetupTokenNotFoundException.class);
        assertThatThrownBy(() -> service.setPassword("nope", "correct-horse"))
                .isInstanceOf(PasswordSetupTokenNotFoundException.class);
    }

    @Test
    void tokenIsValidUntilTwentyFourHoursAndExpiredAfter() {
        clock.advance(Duration.ofHours(24));
        assertThat(service.info(token).email()).isEqualTo("sofia@example.com");

        clock.advance(Duration.ofSeconds(1));
        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.setPassword(token, "correct-horse"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
    }

    @Test
    void settingThePasswordActivatesTheAccountWithAHashedPassword() {
        service.setPassword(token, "correct-horse");

        var updated= accounts.findById(account.id()).orElseThrow();
        assertThat(updated.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(updated.passwordHash()).isNotEqualTo("correct-horse");
        assertThat(encoder.matches("correct-horse", updated.passwordHash())).isTrue();
        assertThat(updated.role()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    void tokenWorksOnlyOnce() {
        service.setPassword(token, "correct-horse");

        assertThatThrownBy(() -> service.setPassword(token, "another-password"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThat(encoder.matches("correct-horse", accounts.findById(account.id()).orElseThrow().passwordHash())).isTrue();
    }

    @Test
    void shortPasswordIsRefusedAndTheTokenStaysUsable() {
        assertThatThrownBy(() -> service.setPassword(token, "1234567")).isInstanceOf(WeakPasswordException.class);

        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
        service.setPassword(token, "12345678");
        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void aDeactivatedAccountCanNoLongerUseItsToken() {
        administration.deactivate(account.id(), "admin");

        assertThatThrownBy(() -> service.info(token)).isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThatThrownBy(() -> service.setPassword(token, "correct-horse"))
                .isInstanceOf(PasswordSetupTokenExpiredException.class);
        assertThat(accounts.findById(account.id()).orElseThrow().status()).isEqualTo(AccountStatus.DEACTIVATED);
    }
}

package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.willThrow;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.mockito.Mockito;
import pt.ua.tqs.penedomove.mail.SimulatedEmailSender;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.UnknownClientException;

@SpringBootTest
@Transactional
class AccountAdministrationServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private AccountRepository accounts;
    @Autowired
    private PasswordSetupTokenRepository tokens;
    private SimulatedEmailSender mailer;
    private AccountAdministrationService service;

    @BeforeEach
    void setUp() {
        mailer= new SimulatedEmailSender();
        var residents= Mockito.mock(ResidentService.class);
        willThrow(new UnknownClientException("zzz")).given(residents).requireClient("zzz");
        service= new AccountAdministrationService(
                accounts, tokens, mailer, residents, new MutableClock(NOW), "http://app.test", Duration.ofHours(24));
    }

    @Test
    void clientManagerIsCreatedPendingAndLinkedToExactlyOneClient() {
        var account= service.createStaffAccount("Carlos", "  Carlos@Org.TEST ", Role.CLIENT_MANAGER, Fixtures.DEMO_CLIENT);

        assertThat(account.id()).isNotBlank();
        assertThat(account.email()).isEqualTo("carlos@org.test");
        assertThat(account.role()).isEqualTo(Role.CLIENT_MANAGER);
        assertThat(account.clientId()).isEqualTo(Fixtures.DEMO_CLIENT);
        assertThat(account.status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
        assertThat(account.passwordHash()).isNull();
        assertThat(accounts.findByEmail("carlos@org.test")).contains(account);
    }

    @Test
    void technicianIsCreatedPendingWithoutAClient() {
        var account= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(account.role()).isEqualTo(Role.TECHNICIAN);
        assertThat(account.clientId()).isNull();
        assertThat(account.status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
    }

    @Test
    void theNewUserGetsOneEmailWithALinkAndTheTokenIsStoredOnlyHashed() {
        var account= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(mailer.sent()).singleElement().satisfies(email -> {
            assertThat(email.to()).isEqualTo("sofia@example.com");
            assertThat(email.body()).contains("http://app.test/set-password?token=");
            var token= MutableClock.tokenIn(email);
            assertThat(tokens.findByTokenHash(token)).isEmpty();
            assertThat(tokens.findByTokenHash(TokenHash.of(token))).hasValueSatisfying(stored -> {
                assertThat(stored.accountId()).isEqualTo(account.id());
                assertThat(stored.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
                assertThat(stored.used()).isFalse();
            });
        });
    }

    @Test
    void eachAccountGetsItsOwnToken() {
        service.createStaffAccount("A", "a@example.com", Role.TECHNICIAN, null);
        service.createStaffAccount("B", "b@example.com", Role.TECHNICIAN, null);

        assertThat(MutableClock.tokenIn(mailer.sent().get(0))).isNotEqualTo(MutableClock.tokenIn(mailer.sent().get(1)));
    }

    @Test
    void clientManagerNeedsAClientThatExists() {
        assertThatThrownBy(() -> service.createStaffAccount("Carlos", "c@example.com", Role.CLIENT_MANAGER, null))
                .isInstanceOf(InvalidStaffAccountException.class);
        assertThatThrownBy(() -> service.createStaffAccount("Carlos", "c@example.com", Role.CLIENT_MANAGER, "zzz"))
                .isInstanceOf(UnknownClientException.class);

        assertThat(accounts.findByEmail("c@example.com")).isEmpty();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void technicianCannotBelongToAClient() {
        assertThatThrownBy(() -> service.createStaffAccount("Sofia", "s@example.com", Role.TECHNICIAN, Fixtures.DEMO_CLIENT))
                .isInstanceOf(InvalidStaffAccountException.class);

        assertThat(accounts.findByEmail("s@example.com")).isEmpty();
    }

    @Test
    void onlyClientManagersAndTechniciansCanBeCreatedHere() {
        for (var role : new Role[] {Role.USER, Role.ADMIN}) {
            assertThatThrownBy(() -> service.createStaffAccount("X", "x@example.com", role, null))
                    .isInstanceOf(InvalidStaffAccountException.class);
        }
        assertThat(accounts.findByEmail("x@example.com")).isEmpty();
    }

    @Test
    void alreadyRegisteredEmailIsRefusedAndNoEmailIsSent() {
        service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThatThrownBy(() -> service.createStaffAccount("Other", "SOFIA@example.com", Role.TECHNICIAN, null))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void deactivatingAnActiveAccountMarksItDeactivated() {
        var id= Fixtures.uuid();
        accounts.add(new Account(id, "Sofia", "sofia@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        var updated= service.deactivate(id, "admin");

        assertThat(updated.status()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(accounts.findById(id)).contains(updated);
    }

    @Test
    void aPendingAccountCanBeDeactivatedAndDeactivatingTwiceIsHarmless() {
        var pending= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(service.deactivate(pending.id(), "admin").status()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(service.deactivate(pending.id(), "admin").status()).isEqualTo(AccountStatus.DEACTIVATED);
    }

    @Test
    void unknownAccountCannotBeDeactivated() {
        assertThatThrownBy(() -> service.deactivate("nope", "admin")).isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void anAdminCannotDeactivateTheirOwnAccount() {
        var id= Fixtures.uuid();
        accounts.add(new Account(id, "Admin", "self-admin@example.com", "hash", Role.ADMIN, null, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> service.deactivate(id, "self-admin@example.com")).isInstanceOf(SelfDeactivationException.class);

        assertThat(accounts.findById(id).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    }
}

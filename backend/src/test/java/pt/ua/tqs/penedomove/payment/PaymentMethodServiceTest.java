package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

/**
 * The service is called without Spring here, so each test plays the transaction itself: synchronization is started
 * before the call, and {@link #commit()} or {@link #rollBack()} ends it as the transaction manager would.
 */
@ExtendWith(OutputCaptureExtension.class)
class PaymentMethodServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-04T10:00:00Z");
    private static final String EMAIL= "emma@a.com";
    private static final String ACCOUNT= "a1";
    private static final CardDetails CARD= new CardDetails("4242424242424242", 12, 2030, "123");
    private static final MbWayDetails MB_WAY= new MbWayDetails("912345000");
    private static final PaymentMethod CURRENT= new PaymentMethod(
            "pm-old", ACCOUNT, PaymentMethodType.CARD, "sim_pm_old", "Visa •••• 4242",
            Instant.parse("2026-11-01T10:00:00Z"));

    private PaymentMethodRepository methods;
    private PaymentGateway gateway;
    private PaymentMethodService service;

    @BeforeEach
    void setUp() {
        methods= mock(PaymentMethodRepository.class);
        gateway= mock(PaymentGateway.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account(ACCOUNT, "Emma", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(methods.active(anyString())).willReturn(Optional.empty());
        service= new PaymentMethodService(methods, gateway, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void endTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static void commit() {
        var synchronizations= TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationUtils.invokeAfterCommit(synchronizations);
        TransactionSynchronizationUtils.invokeAfterCompletion(synchronizations, TransactionSynchronization.STATUS_COMMITTED);
    }

    private static void rollBack() {
        var synchronizations= TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationUtils.invokeAfterCompletion(synchronizations,
                TransactionSynchronization.STATUS_ROLLED_BACK);
    }

    @Test
    void addingStoresOnlyTheGatewayReferenceAndLabel() {
        given(gateway.register(CARD)).willReturn(new Accepted("sim_pm_new", "Visa •••• 4242"));

        var created= service.register(EMAIL, CARD);
        commit();

        var stored= ArgumentCaptor.forClass(PaymentMethod.class);
        verify(methods).add(stored.capture());
        assertThat(stored.getValue()).isEqualTo(created);
        assertThat(created.id()).isNotBlank();
        assertThat(created.accountId()).isEqualTo(ACCOUNT);
        assertThat(created.type()).isEqualTo(PaymentMethodType.CARD);
        assertThat(created.gatewayReference()).isEqualTo("sim_pm_new");
        assertThat(created.label()).isEqualTo("Visa •••• 4242");
        assertThat(created.createdAt()).isEqualTo(NOW);
        verify(methods, never()).markRemoved(anyString(), any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void replacingRegistersTheNewMethodAndRemovesTheOldOneFromTheSandboxOnlyAfterCommit() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(MB_WAY)).willReturn(new Accepted("sim_pm_new", "MB WAY •••• 000"));

        var created= service.register(EMAIL, MB_WAY);

        assertThat(created.type()).isEqualTo(PaymentMethodType.MB_WAY);
        var order= inOrder(gateway, methods);
        order.verify(gateway).register(MB_WAY);
        order.verify(methods).lockAccount(ACCOUNT);
        order.verify(methods).active(ACCOUNT);
        order.verify(methods).markRemoved("pm-old", NOW);
        order.verify(methods).add(created);
        verify(gateway, never()).remove(anyString());

        commit();

        verify(gateway).remove("sim_pm_old");
        verify(gateway, never()).remove("sim_pm_new");
    }

    @Test
    void theAccountIsLockedBeforeItsActiveMethodIsRead() {
        given(gateway.register(CARD)).willReturn(new Accepted("sim_pm_new", "Visa •••• 4242"));

        service.register(EMAIL, CARD);

        var order= inOrder(methods);
        order.verify(methods).lockAccount(ACCOUNT);
        order.verify(methods).active(ACCOUNT);
    }

    @Test
    void rollbackAfterTheSandboxAcceptedTheNewMethodRemovesItFromTheSandboxAndKeepsTheOldOne() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(MB_WAY)).willReturn(new Accepted("sim_pm_new", "MB WAY •••• 000"));

        service.register(EMAIL, MB_WAY);
        rollBack();

        verify(gateway).remove("sim_pm_new");
        verify(gateway, never()).remove("sim_pm_old");
    }

    @Test
    void secondActiveMethodRefusedByTheDatabaseIsAConflictAndTheNewReferenceIsRemovedOnRollback() {
        given(gateway.register(CARD)).willReturn(new Accepted("sim_pm_new", "Visa •••• 4242"));
        willThrow(new DuplicateKeyException("payment_method_one_active_idx")).given(methods).add(any());

        assertThatThrownBy(() -> service.register(EMAIL, CARD))
                .isInstanceOf(PaymentMethodConflictException.class)
                .hasMessage("Your payment method was changed by another request at the same time. Try again.");
        verify(gateway, never()).remove(anyString());

        rollBack();

        verify(gateway).remove("sim_pm_new");
    }

    @Test
    void sandboxFailureAfterCommitIsLoggedAndNotPropagated(CapturedOutput output) {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(MB_WAY)).willReturn(new Accepted("sim_pm_new", "MB WAY •••• 000"));
        willThrow(new IllegalStateException("sandbox down for 912345000")).given(gateway).remove(anyString());
        service.register(EMAIL, MB_WAY);

        assertThatNoException().isThrownBy(PaymentMethodServiceTest::commit);

        assertThat(output.getAll()).contains("sim_pm_old").contains("IllegalStateException")
                .doesNotContain("912345000");
    }

    @Test
    void sandboxFailureAfterRollbackIsLoggedAndNotPropagated(CapturedOutput output) {
        given(gateway.register(MB_WAY)).willReturn(new Accepted("sim_pm_new", "MB WAY •••• 000"));
        willThrow(new IllegalStateException("sandbox down for 912345000")).given(gateway).remove(anyString());
        service.register(EMAIL, MB_WAY);

        assertThatNoException().isThrownBy(PaymentMethodServiceTest::rollBack);

        assertThat(output.getAll()).contains("sim_pm_new").contains("IllegalStateException")
                .doesNotContain("912345000");
    }

    @Test
    void refusalKeepsTheCurrentMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(CARD)).willReturn(new Refused(RefusalReason.CARD_DECLINED));

        assertThatThrownBy(() -> service.register(EMAIL, CARD))
                .isInstanceOfSatisfying(PaymentMethodRefusedException.class,
                        e -> assertThat(e.reason()).isEqualTo(RefusalReason.CARD_DECLINED))
                .hasMessage("The card was declined by the payment sandbox.");
        commit();

        verify(methods, never()).markRemoved(anyString(), any());
        verify(methods, never()).add(any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void currentIsTheActiveMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        assertThat(service.current(EMAIL)).contains(CURRENT);
    }

    @Test
    void currentIsEmptyWithoutAMethod() {
        assertThat(service.current(EMAIL)).isEmpty();
    }

    @Test
    void removingMarksTheMethodRemovedAndRemovesItFromTheSandboxOnlyAfterCommit() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        service.remove(EMAIL);

        verify(methods).markRemoved("pm-old", NOW);
        verify(gateway, never()).remove(anyString());

        commit();

        verify(gateway).remove("sim_pm_old");
    }

    @Test
    void removalThatIsRolledBackLeavesTheSandboxAlone() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        service.remove(EMAIL);
        rollBack();

        verify(gateway, never()).remove(anyString());
    }

    @Test
    void removingWithoutAMethodDoesNothing() {
        service.remove(EMAIL);
        commit();

        verify(methods, never()).markRemoved(anyString(), any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void accountWithAnActiveMethodHasAValidPaymentMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        assertThat(service.hasValidPaymentMethod(ACCOUNT)).isTrue();
    }

    @Test
    void accountWithoutAnActiveMethodHasNoValidPaymentMethod() {
        assertThat(service.hasValidPaymentMethod(ACCOUNT)).isFalse();
    }

    @Test
    void unknownAccountIsAnError() {
        assertThatThrownBy(() -> service.current("ghost@a.com")).isInstanceOf(IllegalStateException.class);
    }
}

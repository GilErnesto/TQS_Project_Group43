package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;
import pt.ua.tqs.penedomove.payment.ChargePaymentService.Outcome;

/**
 * The charge is created at 10:00 and due at 10:30 (BR8); the clock reads 10:01 unless a test says otherwise.
 * Repositories and gateway are mocks; the transactions are played by {@link TransactionOperations#withoutTransaction()}.
 */
class ChargePaymentServiceTest {

    private static final Instant CREATED= Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant DUE= CREATED.plus(Duration.ofMinutes(30));
    private static final Instant NOW= CREATED.plusSeconds(60);
    private static final String CHARGE= "c1";
    private static final String ACCOUNT= "a1";
    private static final BigDecimal AMOUNT= new BigDecimal("4.50");
    private static final PaymentMethod CARD= new PaymentMethod("pm1", ACCOUNT, PaymentMethodType.CARD, "sim_pm_card",
            "Visa •••• 4242", CREATED.minusSeconds(3600));

    private ChargeRepository charges;
    private PaymentAttemptRepository attempts;
    private PaymentMethodRepository methods;
    private RevenueShareRepository revenue;
    private PaymentGateway gateway;

    @BeforeEach
    void setUp() {
        charges= mock(ChargeRepository.class);
        attempts= mock(PaymentAttemptRepository.class);
        methods= mock(PaymentMethodRepository.class);
        revenue= mock(RevenueShareRepository.class);
        gateway= mock(PaymentGateway.class);
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CARD));
    }

    private ChargePaymentService serviceAt(Instant now) {
        return new ChargePaymentService(charges, attempts, methods, revenue, gateway,
                TransactionOperations.withoutTransaction(), Clock.fixed(now, ZoneOffset.UTC));
    }

    private ChargePaymentService service() {
        return serviceAt(NOW);
    }

    private void stored(ChargeStatus status, BigDecimal amount) {
        given(charges.lock(CHARGE)).willReturn(
                Optional.of(new Charge(CHARGE, ACCOUNT, ChargeKind.TRIP, amount, status, DUE)));
    }

    private void pending() {
        stored(ChargeStatus.PENDING, AMOUNT);
    }

    private PaymentAttempt recordedAttempt() {
        var attempt= ArgumentCaptor.forClass(PaymentAttempt.class);
        verify(attempts).add(attempt.capture());
        return attempt.getValue();
    }

    @Test
    void aSuccessfulChargePaysTheChargeWithTheChargeIdAsIdempotencyKey() {
        pending();
        given(gateway.charge("sim_pm_card", AMOUNT, CHARGE)).willReturn(new GatewayCharge.Succeeded("sim_tx_1"));

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.PAID);

        var attempt= recordedAttempt();
        assertThat(attempt).usingRecursiveComparison().ignoringFields("id").isEqualTo(
                new PaymentAttempt(null, CHARGE, "pm1", "sim_tx_1", PaymentAttemptStatus.SUCCEEDED, NOW));
        assertThat(attempt.id()).isNotBlank();
        verify(charges).markPaid(CHARGE, NOW);
    }

    @Test
    void theChargeIsLockedBeforeAnythingElseIsReadOrSent() {
        pending();
        given(gateway.charge(anyString(), any(), anyString())).willReturn(new GatewayCharge.Succeeded("sim_tx_1"));

        service().collect(CHARGE);

        var order= inOrder(charges, attempts, methods, gateway, revenue);
        order.verify(charges).lock(CHARGE);
        order.verify(attempts).hasAny(CHARGE);
        order.verify(methods).active(ACCOUNT);
        order.verify(gateway).charge("sim_pm_card", AMOUNT, CHARGE);
        order.verify(attempts).add(any());
        order.verify(charges).markPaid(CHARGE, NOW);
        order.verify(revenue).record(CHARGE, NOW);
    }

    @Test
    void aRefusedChargeIsRecordedAndTheChargeStaysPending() {
        pending();
        given(gateway.charge("sim_pm_card", AMOUNT, CHARGE))
                .willReturn(new GatewayCharge.Refused("sim_tx_2", RefusalReason.CARD_DECLINED));

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.REFUSED);

        assertThat(recordedAttempt().status()).isEqualTo(PaymentAttemptStatus.REFUSED);
        assertThat(recordedAttempt().gatewayReference()).isEqualTo("sim_tx_2");
        verify(charges, never()).markPaid(anyString(), any());
        verifyNoInteractions(revenue);
        verify(charges, never()).markUnpaid(any());
    }

    @Test
    void anMbWayChargeAwaitingApprovalIsRecordedAsPendingAndTheChargeStaysPending() {
        pending();
        given(gateway.charge("sim_pm_card", AMOUNT, CHARGE)).willReturn(new GatewayCharge.Pending("sim_tx_3"));

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.AWAITING_APPROVAL);

        assertThat(recordedAttempt().status()).isEqualTo(PaymentAttemptStatus.PENDING);
        verify(charges, never()).markPaid(anyString(), any());
        verifyNoInteractions(revenue);
    }

    @Test
    void withoutAPaymentMethodNothingIsSentNorRecorded() {
        pending();
        given(methods.active(ACCOUNT)).willReturn(Optional.empty());

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.NO_PAYMENT_METHOD);

        verifyNoInteractions(gateway);
        verify(attempts, never()).add(any());
        verify(charges, never()).markPaid(anyString(), any());
        verifyNoInteractions(revenue);
    }

    @Test
    void aChargeAlreadySentIsNotSentAgain() {
        pending();
        given(attempts.hasAny(CHARGE)).willReturn(true);

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.ALREADY_SENT);

        verifyNoInteractions(gateway);
        verify(attempts, never()).add(any());
    }

    @Test
    void aRepeatedEventAfterARefusalDoesNotCallTheGatewayAgain() {
        // The first event: the gateway refuses and the attempt is recorded.
        pending();
        given(gateway.charge("sim_pm_card", AMOUNT, CHARGE))
                .willReturn(new GatewayCharge.Refused("sim_tx_2", RefusalReason.CARD_DECLINED));
        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.REFUSED);
        // The same event again: the charge is still pending, but it now has that refused attempt.
        given(attempts.hasAny(CHARGE)).willReturn(true);

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.ALREADY_SENT);

        verify(gateway).charge("sim_pm_card", AMOUNT, CHARGE);
        verify(attempts).add(any());
    }

    @Test
    void aChargeThatIsNoLongerPendingIsLeftAlone() {
        for (var status : List.of(ChargeStatus.PAID, ChargeStatus.UNPAID, ChargeStatus.REFUNDED)) {
            stored(status, AMOUNT);

            assertThat(service().collect(CHARGE)).as(status.name()).isEqualTo(Outcome.NOT_PENDING);
        }
        verifyNoInteractions(gateway);
        verify(attempts, never()).add(any());
    }

    @Test
    void anUnknownChargeIsLeftAlone() {
        given(charges.lock(CHARGE)).willReturn(Optional.empty());

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.NOT_PENDING);

        verifyNoInteractions(gateway);
    }

    @Test
    void aChargeOfZeroIsNeverSent() {
        stored(ChargeStatus.PENDING, new BigDecimal("0.00"));

        assertThat(service().collect(CHARGE)).isEqualTo(Outcome.NOTHING_TO_PAY);

        verifyNoInteractions(gateway);
    }

    @Test
    void untilOneSecondBeforeItIsDueTheChargeIsStillSent() {
        pending();
        given(gateway.charge("sim_pm_card", AMOUNT, CHARGE)).willReturn(new GatewayCharge.Succeeded("sim_tx_1"));

        assertThat(serviceAt(DUE.minusSeconds(1)).collect(CHARGE)).isEqualTo(Outcome.PAID);
    }

    @Test
    void onceThePaymentWindowHasClosedTheChargeIsNotSent() {
        pending();

        assertThat(serviceAt(DUE).collect(CHARGE)).isEqualTo(Outcome.OVERDUE);

        verifyNoInteractions(gateway);
        verify(attempts, never()).add(any());
    }

    @Test
    void aGatewayFailureRecordsNothingAndIsThrownSoTheTransactionRollsBack() {
        pending();
        willThrow(new IllegalStateException("sandbox down")).given(gateway).charge(anyString(), any(), anyString());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service().collect(CHARGE))
                .isInstanceOf(IllegalStateException.class);

        verify(attempts, never()).add(any());
        verify(charges, never()).markPaid(anyString(), any());
        verifyNoInteractions(revenue);
    }

    @Test
    void collectPendingSendsEveryPendingChargeNeverSentWhoseWindowIsOpen() {
        given(charges.pendingWithoutAttempt(NOW)).willReturn(List.of("c1", "c2"));
        given(charges.lock(anyString())).willAnswer(call -> Optional.of(
                new Charge(call.getArgument(0), ACCOUNT, ChargeKind.TRIP, AMOUNT, ChargeStatus.PENDING, DUE)));
        given(gateway.charge(anyString(), any(), anyString())).willReturn(new GatewayCharge.Succeeded("sim_tx"));

        assertThat(service().collectPending()).isEqualTo(2);

        verify(gateway).charge("sim_pm_card", AMOUNT, "c1");
        verify(gateway).charge("sim_pm_card", AMOUNT, "c2");
        verify(charges).markPaid("c1", NOW);
        verify(charges).markPaid("c2", NOW);
    }

    @Test
    void collectPendingCarriesOnWhenOneChargeFails() {
        given(charges.pendingWithoutAttempt(NOW)).willReturn(List.of("c1", "c2"));
        given(charges.lock(anyString())).willAnswer(call -> Optional.of(
                new Charge(call.getArgument(0), ACCOUNT, ChargeKind.TRIP, AMOUNT, ChargeStatus.PENDING, DUE)));
        given(gateway.charge("sim_pm_card", AMOUNT, "c1")).willThrow(new IllegalStateException("sandbox down"));
        given(gateway.charge("sim_pm_card", AMOUNT, "c2")).willReturn(new GatewayCharge.Succeeded("sim_tx"));

        assertThat(service().collectPending()).isEqualTo(1);

        verify(charges).markPaid("c2", NOW);
        verify(charges, never()).markPaid("c1", NOW);
    }

    @Test
    void expireOverdueExpiresTheWaitingAttemptsAndMarksTheChargesUnpaid() {
        given(charges.lockOverdue(DUE)).willReturn(List.of("c1", "c2"));

        assertThat(serviceAt(DUE).expireOverdue()).isEqualTo(2);

        var order= inOrder(charges, attempts);
        order.verify(charges).lockOverdue(DUE);
        order.verify(attempts).expirePending(List.of("c1", "c2"));
        order.verify(charges).markUnpaid(List.of("c1", "c2"));
        verifyNoInteractions(gateway);
    }

    @Test
    void expireOverdueWithNothingOverdueChangesNothing() {
        given(charges.lockOverdue(NOW)).willReturn(List.of());

        assertThat(service().expireOverdue()).isZero();

        verify(attempts, never()).expirePending(any());
        verify(charges, never()).markUnpaid(any());
    }
}

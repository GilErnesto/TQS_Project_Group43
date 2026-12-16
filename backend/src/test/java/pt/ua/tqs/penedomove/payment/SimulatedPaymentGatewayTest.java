package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import pt.ua.tqs.penedomove.payment.GatewayCharge.Pending;
import pt.ua.tqs.penedomove.payment.GatewayCharge.Succeeded;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

class SimulatedPaymentGatewayTest {

    private static final Clock DEC_2026= Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);

    private SimulatedPaymentGateway gateway;

    @BeforeEach
    void setUp() {
        gateway= new SimulatedPaymentGateway(DEC_2026);
    }

    private static CardDetails card(String number) {
        return new CardDetails(number, 12, 2030, "123");
    }

    @ParameterizedTest
    @CsvSource({
        "4242424242424242, Visa •••• 4242",
        "5555555555554444, Mastercard •••• 4444",
        "2223003122003222, Mastercard •••• 3222",
        "378282246310005, American Express •••• 0005",
        "6011111111111117, Card •••• 1117"
    })
    void acceptedCardIsLabelledWithBrandAndLastFourDigits(String number, String label) {
        var registration= gateway.register(card(number));

        assertThat(registration).isInstanceOfSatisfying(Accepted.class, accepted -> {
            assertThat(accepted.label()).isEqualTo(label);
            assertThat(accepted.reference()).startsWith("sim_pm_").doesNotContain(number);
        });
    }

    @Test
    void everyRegistrationGetsItsOwnReference() {
        var first= (Accepted) gateway.register(card("4242424242424242"));
        var second= (Accepted) gateway.register(card("4242424242424242"));

        assertThat(first.reference()).isNotEqualTo(second.reference());
    }

    @Test
    void declineTestCardIsRefused() {
        assertThat(gateway.register(card("4000000000000002"))).isEqualTo(new Refused(RefusalReason.CARD_DECLINED));
    }

    @Test
    void numberFailingTheLuhnCheckIsRefused() {
        assertThat(gateway.register(card("4242424242424241")))
                .isEqualTo(new Refused(RefusalReason.INVALID_CARD_NUMBER));
    }

    @Test
    void cardThatExpiredLastMonthIsRefused() {
        assertThat(gateway.register(new CardDetails("4242424242424242", 11, 2026, "123")))
                .isEqualTo(new Refused(RefusalReason.CARD_EXPIRED));
    }

    @Test
    void cardIsValidUntilTheEndOfItsExpiryMonth() {
        assertThat(gateway.register(new CardDetails("4242424242424242", 12, 2026, "123")))
                .isInstanceOf(Accepted.class);
    }

    @Test
    void mbWayNumberIsLabelledWithItsLastThreeDigits() {
        var registration= gateway.register(new MbWayDetails("912345000"));

        assertThat(registration).isInstanceOfSatisfying(Accepted.class, accepted -> {
            assertThat(accepted.label()).isEqualTo("MB WAY •••• 000");
            assertThat(accepted.reference()).startsWith("sim_pm_").doesNotContain("912345000");
        });
    }

    @Test
    void mbWayDeclineTestNumberIsRefused() {
        assertThat(gateway.register(new MbWayDetails("910000000")))
                .isEqualTo(new Refused(RefusalReason.MB_WAY_DECLINED));
    }

    @Test
    void removingIsIdempotent() {
        var accepted= (Accepted) gateway.register(card("4242424242424242"));

        gateway.remove(accepted.reference());

        assertThatNoException().isThrownBy(() -> gateway.remove(accepted.reference()));
    }

    @Test
    void anySandboxReferenceCanBeRemovedEvenOneThisInstanceNeverIssued() {
        var accepted= (Accepted) new SimulatedPaymentGateway(DEC_2026).register(card("4242424242424242"));

        assertThatNoException().isThrownBy(() -> gateway.remove(accepted.reference()));
        assertThatNoException().isThrownBy(() -> gateway.remove("sim_pm_" + UUID.randomUUID()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"pm_1Q2w3E4r5T6y", "SIM_PM_1", "sim_pm"})
    void referenceThatDoesNotComeFromTheSandboxIsRejected(String reference) {
        assertThatThrownBy(() -> gateway.remove(reference))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Not a payment sandbox reference.");
    }

    // US4.2: charging a registered payment method.

    private static final BigDecimal AMOUNT= new BigDecimal("4.50");
    private static final String CHARGE_ID= "8f0c6d0e-5f43-4a0b-9d0e-3c1f6e7b2a11";

    private String referenceOf(PaymentMethodDetails details) {
        return ((Accepted) gateway.register(details)).reference();
    }

    @Test
    void anOrdinaryCardIsCharged() {
        var charge= gateway.charge(referenceOf(card("4242424242424242")), AMOUNT, CHARGE_ID);

        assertThat(charge).isInstanceOfSatisfying(Succeeded.class,
                succeeded -> assertThat(succeeded.transactionReference()).startsWith("sim_tx_"));
    }

    @Test
    void theChargeDeclineTestCardIsRegisteredButRefusedWhenCharged() {
        var registration= gateway.register(card(SimulatedPaymentGateway.CHARGE_DECLINED_CARD));
        assertThat(registration).isInstanceOfSatisfying(Accepted.class, accepted -> {
            assertThat(accepted.label()).isEqualTo("Visa •••• 0341");
            assertThat(accepted.reference()).startsWith("sim_pm_").doesNotContain("4000000000000341");
        });

        var charge= gateway.charge(((Accepted) registration).reference(), AMOUNT, CHARGE_ID);

        assertThat(charge).isInstanceOfSatisfying(GatewayCharge.Refused.class, refused -> {
            assertThat(refused.reason()).isEqualTo(RefusalReason.CARD_DECLINED);
            assertThat(refused.transactionReference()).startsWith("sim_tx_");
        });
    }

    @Test
    void anOrdinaryMbWayNumberApprovesAtOnce() {
        var charge= gateway.charge(referenceOf(new MbWayDetails("912345000")), AMOUNT, CHARGE_ID);

        assertThat(charge).isInstanceOf(Succeeded.class);
    }

    @Test
    void theNeverApprovingMbWayTestNumberIsRegisteredButTheChargeStaysPending() {
        var registration= gateway.register(new MbWayDetails(SimulatedPaymentGateway.NEVER_APPROVING_MB_WAY));
        assertThat(registration).isInstanceOfSatisfying(Accepted.class, accepted -> {
            assertThat(accepted.label()).isEqualTo("MB WAY •••• 001");
            assertThat(accepted.reference()).startsWith("sim_pm_").doesNotContain("910000001");
        });

        var charge= gateway.charge(((Accepted) registration).reference(), AMOUNT, CHARGE_ID);

        assertThat(charge).isInstanceOfSatisfying(Pending.class,
                pending -> assertThat(pending.transactionReference()).startsWith("sim_tx_"));
    }

    @Test
    void theBehaviourTravelsInTheReferenceSoAnotherInstanceChargesTheSameWay() {
        var declining= referenceOf(card(SimulatedPaymentGateway.CHARGE_DECLINED_CARD));
        var pending= referenceOf(new MbWayDetails(SimulatedPaymentGateway.NEVER_APPROVING_MB_WAY));
        var afterRestart= new SimulatedPaymentGateway(DEC_2026);

        assertThat(afterRestart.charge(declining, AMOUNT, CHARGE_ID)).isInstanceOf(GatewayCharge.Refused.class);
        assertThat(afterRestart.charge(pending, AMOUNT, CHARGE_ID)).isInstanceOf(Pending.class);
    }

    @Test
    void eachChargeGetsItsOwnTransactionReference() {
        var reference= referenceOf(card("4242424242424242"));

        assertThat(gateway.charge(reference, AMOUNT, CHARGE_ID).transactionReference())
                .isNotEqualTo(gateway.charge(reference, AMOUNT, "another-charge").transactionReference());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"pm_1Q2w3E4r5T6y", "SIM_PM_1", "sim_pm"})
    void chargingAReferenceThatDoesNotComeFromTheSandboxIsRejected(String reference) {
        assertThatThrownBy(() -> gateway.charge(reference, AMOUNT, CHARGE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Not a payment sandbox reference.");
    }

    @ParameterizedTest
    @ValueSource(strings= {"0", "0.00", "-1.00"})
    void onlyAPositiveAmountCanBeCharged(String amount) {
        var reference= referenceOf(card("4242424242424242"));

        assertThatThrownBy(() -> gateway.charge(reference, new BigDecimal(amount), CHARGE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The amount to charge must be more than zero.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {" "})
    void aChargeNeedsAnIdempotencyKey(String key) {
        var reference= referenceOf(card("4242424242424242"));

        assertThatThrownBy(() -> gateway.charge(reference, AMOUNT, key))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A charge needs an idempotency key.");
    }

    @Test
    void referencesWithAChargeBehaviourCanStillBeRemoved() {
        var declining= referenceOf(card(SimulatedPaymentGateway.CHARGE_DECLINED_CARD));

        assertThatNoException().isThrownBy(() -> gateway.remove(declining));
    }

    @Test
    void aTransactionOfTheSandboxCanBeRefunded() {
        // Testa: a sandbox devolve o dinheiro de uma cobrança sua.
        // Como: cobra um cartão e devolve essa transação.
        // Espera: nenhuma exceção.
        var transaction= gateway.charge(referenceOf(card("4242424242424242")), AMOUNT, CHARGE_ID).transactionReference();

        assertThatCode(() -> gateway.refund(transaction, AMOUNT, "refund-1")).doesNotThrowAnyException();
    }

    @Test
    void aRefundThatMakesNoSenseIsAProgrammingError() {
        // Testa: uma devolução sem transação da sandbox, sem valor ou sem chave é um erro de programação.
        // Como: cada um dos três em falta.
        // Espera: IllegalArgumentException com a razão.
        refundRefused(null, AMOUNT, "k", "Not a payment sandbox transaction.");
        refundRefused("pi_other", AMOUNT, "k", "Not a payment sandbox transaction.");
        refundRefused("sim_tx_1", null, "k", "The amount to refund must be more than zero.");
        refundRefused("sim_tx_1", BigDecimal.ZERO, "k", "The amount to refund must be more than zero.");
        refundRefused("sim_tx_1", AMOUNT, null, "A refund needs an idempotency key.");
        refundRefused("sim_tx_1", AMOUNT, " ", "A refund needs an idempotency key.");
    }

    private void refundRefused(String transaction, BigDecimal amount, String key, String message) {
        assertThatThrownBy(() -> gateway.refund(transaction, amount, key))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);
    }
}

package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    void chargingASandboxMethodIsPaidWithAReferenceThatSaysNothingAboutTheMethod() {
        // Testa: cobrar um método registado no sandbox.
        // Como: regista um cartão e cobra 4.50 € à referência devolvida.
        // Espera: Paid com uma referência "sim_ch_" que não repete a referência do método.
        var accepted= (Accepted) gateway.register(card("4242424242424242"));

        var charge= gateway.charge(accepted.reference(), new BigDecimal("4.50"));

        assertThat(charge).isInstanceOfSatisfying(GatewayCharge.Paid.class, paid ->
                assertThat(paid.reference()).startsWith("sim_ch_").doesNotContain(accepted.reference()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"pm_1Q2w3E4r5T6y", "sim_ch_1"})
    void chargingAReferenceThatIsNotAMethodOfTheSandboxIsRejected(String reference) {
        // Testa: cobrar uma referência que não é de um método do sandbox.
        // Como: cobra nulo, vazio, uma referência de outro fornecedor e uma referência de cobrança.
        // Espera: IllegalArgumentException.
        assertThatThrownBy(() -> gateway.charge(reference, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Not a payment sandbox reference.");
    }
}

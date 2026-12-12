package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

class ChargeRefundServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-11T10:00:00Z");
    private static final String CHARGE= "00000000-0000-0000-0000-0000000000c1";
    private static final BigDecimal AMOUNT= new BigDecimal("4.50");

    private ChargeRepository charges;
    private PaymentAttemptRepository attempts;
    private RevenueShareRepository revenue;
    private PaymentGateway gateway;
    private ChargeRefundService service;

    @BeforeEach
    void setUp() {
        charges= mock(ChargeRepository.class);
        attempts= mock(PaymentAttemptRepository.class);
        revenue= mock(RevenueShareRepository.class);
        gateway= mock(PaymentGateway.class);
        service= new ChargeRefundService(charges, attempts, revenue, gateway, Clock.fixed(NOW, ZoneOffset.UTC));
        stored(ChargeStatus.PAID);
        given(attempts.successfulReference(CHARGE)).willReturn(Optional.of("sim_tx_1"));
    }

    private void stored(ChargeStatus status) {
        given(charges.lock(CHARGE)).willReturn(
                Optional.of(new Charge(CHARGE, "a1", ChargeKind.TRIP, AMOUNT, status, NOW)));
    }

    private void refused(String id, HttpStatus status, String message) {
        assertThatThrownBy(() -> service.refund(id))
                .isInstanceOfSatisfying(ChargeException.class, e -> assertThat(e.status()).isEqualTo(status))
                .hasMessage(message);
        verifyNoInteractions(gateway, revenue);
        verify(charges, never()).markRefunded(any());
    }

    @Test
    void refundingGivesTheMoneyBackAndReversesTheCommission() {
        // Testa: AC3 da US4.4, a devolução reverte a comissão.
        // Como: cobrança paga de 4.50 €, com a transação sim_tx_1.
        // Espera: o gateway devolve, a cobrança fica REFUNDED e a comissão é revertida, por esta ordem.
        assertThat(service.refund(CHARGE)).isEqualTo(
                new RefundedCharge(CHARGE, ChargeKind.TRIP, AMOUNT, ChargeStatus.REFUNDED, NOW));

        var order= inOrder(charges, gateway, revenue);
        order.verify(charges).lock(CHARGE);
        order.verify(gateway).refund("sim_tx_1", AMOUNT, "refund-" + CHARGE);
        order.verify(charges).markRefunded(CHARGE);
        order.verify(revenue).reverse(CHARGE, NOW);
    }

    @Test
    void aChargeIsRefundedOnlyOnce() {
        // Testa: devolver duas vezes.
        // Como: a cobrança já está REFUNDED.
        // Espera: 409 e o gateway não é chamado.
        stored(ChargeStatus.REFUNDED);

        refused(CHARGE, HttpStatus.CONFLICT, "The charge was already refunded.");
    }

    @ParameterizedTest
    @EnumSource(value= ChargeStatus.class, names= {"PENDING", "UNPAID"})
    void aChargeThatWasNotPaidIsNotRefunded(ChargeStatus status) {
        // Testa: só se devolve o que foi pago.
        // Como: a cobrança está PENDING ou UNPAID.
        // Espera: 409.
        stored(status);

        refused(CHARGE, HttpStatus.CONFLICT, "Only a paid charge can be refunded.");
    }

    @Test
    void anUnknownChargeIsNotFound() {
        // Testa: um id que não existe ou que não é um id.
        // Como: um UUID desconhecido e um texto qualquer.
        // Espera: 404 nos dois.
        refused("00000000-0000-0000-0000-0000000000c9", HttpStatus.NOT_FOUND, "Charge not found.");
        refused("nope", HttpStatus.NOT_FOUND, "Charge not found.");
    }

    @Test
    void aChargeWithoutItsPaymentIsNotRefunded() {
        // Testa: sem a transação não há o que devolver.
        // Como: a cobrança está paga mas não tem tentativa bem sucedida.
        // Espera: 409.
        given(attempts.successfulReference(CHARGE)).willReturn(Optional.empty());

        refused(CHARGE, HttpStatus.CONFLICT, "The payment of this charge was not found.");
    }

    @Test
    void whenTheGatewayFailsNothingChanges() {
        // Testa: o fornecedor falha a devolução.
        // Como: o gateway lança uma exceção.
        // Espera: a exceção sobe, e nem a cobrança nem a comissão mudam.
        willThrow(new IllegalStateException("sandbox down")).given(gateway).refund(any(), any(), any());

        assertThatThrownBy(() -> service.refund(CHARGE)).isInstanceOf(IllegalStateException.class);

        verify(charges, never()).markRefunded(any());
        verifyNoInteractions(revenue);
    }
}

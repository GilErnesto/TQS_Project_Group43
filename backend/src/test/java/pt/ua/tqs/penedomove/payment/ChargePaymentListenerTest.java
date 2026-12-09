package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionOperations;
import pt.ua.tqs.penedomove.booking.NoShowCharged;
import pt.ua.tqs.penedomove.booking.TripEnded;

@ExtendWith(OutputCaptureExtension.class)
class ChargePaymentListenerTest {

    private static final BigDecimal AMOUNT= new BigDecimal("4.50");

    private ChargePaymentService payments;
    private ChargePaymentListener listener;

    @BeforeEach
    void setUp() {
        payments= mock(ChargePaymentService.class);
        listener= new ChargePaymentListener(payments, TransactionOperations.withoutTransaction());
    }

    @Test
    void anEndedTripIsCharged() {
        listener.on(new TripEnded("t1", "a1", "c1", AMOUNT));

        verify(payments).collect("c1");
    }

    @Test
    void aNoShowFeeIsCharged() {
        listener.on(new NoShowCharged("b1", "a1", "c2", new BigDecimal("4.00")));

        verify(payments).collect("c2");
    }

    @Test
    void aTripWithoutChargeIsIgnored() {
        listener.on(new TripEnded("t1", "a1", null, BigDecimal.ZERO));

        verify(payments, never()).collect(anyString());
    }

    @Test
    void aZeroAmountIsIgnoredEvenWithACharge() {
        listener.on(new TripEnded("t1", "a1", "c1", new BigDecimal("0.00")));
        listener.on(new NoShowCharged("b1", "a1", "c2", BigDecimal.ZERO));
        listener.on(new NoShowCharged("b1", "a1", null, AMOUNT));

        verify(payments, never()).collect(anyString());
    }

    @Test
    void aFailureIsLoggedAndNotThrownBecauseTheTripIsAlreadyCommitted(CapturedOutput output) {
        given(payments.collect("c1")).willThrow(new IllegalStateException("sandbox down for 4242424242424242"));

        assertThatNoException().isThrownBy(() -> listener.on(new TripEnded("t1", "a1", "c1", AMOUNT)));

        assertThat(output).contains("c1", "IllegalStateException").doesNotContain("4242424242424242");
    }
}

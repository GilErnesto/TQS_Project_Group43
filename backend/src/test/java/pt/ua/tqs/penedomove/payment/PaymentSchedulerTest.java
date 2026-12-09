package pt.ua.tqs.penedomove.payment;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

class PaymentSchedulerTest {

    @Test
    void closesThePaymentWindowsBeforeSendingThePendingCharges() {
        var payments= mock(ChargePaymentService.class);

        new PaymentScheduler(payments).collectCharges();

        var order= inOrder(payments);
        order.verify(payments).expireOverdue();
        order.verify(payments).collectPending();
    }
}

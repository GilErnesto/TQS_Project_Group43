package pt.ua.tqs.penedomove.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Every few seconds, closes the payment window of the charges that are due (BR8) and then sends the pending charges
 * whose event was missed (US4.2). Turned off with {@code penedomove.payment.scheduler.enabled=false}, as the tests do:
 * they call {@link ChargePaymentService} themselves, at the moment they choose.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name= "penedomove.payment.scheduler.enabled", havingValue= "true", matchIfMissing= true)
class PaymentScheduler {

    private final ChargePaymentService payments;

    PaymentScheduler(ChargePaymentService payments) {
        this.payments= payments;
    }

    @Scheduled(fixedDelayString= "${penedomove.payment.check-every-ms:15000}")
    void collectCharges() {
        payments.expireOverdue();
        payments.collectPending();
    }
}

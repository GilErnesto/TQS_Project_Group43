package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.booking.NoShowCharged;
import pt.ua.tqs.penedomove.booking.TripEnded;

/**
 * Sends the charge of an ended trip or of a no-show to the user's payment method (US4.2) as soon as the Epic 8
 * transaction that created it has committed: the charge is then stored, and the gateway is not called inside that
 * transaction. A trip that cost nothing, or a zero fee, has nothing to send.
 *
 * <p>The listener runs after the commit, so the trip or the booking has already ended: a failure here must not reach
 * the user's request. It is logged and the charge stays pending, without an attempt, so {@link PaymentScheduler}
 * sends it on its next run. The collection runs in a new transaction of its own, as Spring requires after a commit.
 */
@Component
class ChargePaymentListener {

    private static final Logger LOG= LoggerFactory.getLogger(ChargePaymentListener.class);

    private final ChargePaymentService payments;
    private final TransactionOperations transactions;

    @Autowired
    ChargePaymentListener(ChargePaymentService payments, PlatformTransactionManager transactionManager) {
        this(payments, newTransaction(transactionManager));
    }

    ChargePaymentListener(ChargePaymentService payments, TransactionOperations transactions) {
        this.payments= payments;
        this.transactions= transactions;
    }

    @TransactionalEventListener(phase= TransactionPhase.AFTER_COMMIT)
    void on(TripEnded event) {
        collect(event.chargeId(), event.amount());
    }

    @TransactionalEventListener(phase= TransactionPhase.AFTER_COMMIT)
    void on(NoShowCharged event) {
        collect(event.chargeId(), event.amount());
    }

    private void collect(String chargeId, BigDecimal amount) {
        if (chargeId == null || amount == null || amount.signum() <= 0) {
            return;
        }
        try {
            transactions.execute(status -> payments.collect(chargeId));
        } catch (RuntimeException e) {
            LOG.warn("Charge {} could not be sent to the payment gateway ({}); the scheduler will try again.",
                    chargeId, e.getClass().getName());
        }
    }

    private static TransactionOperations newTransaction(PlatformTransactionManager transactionManager) {
        var template= new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }
}

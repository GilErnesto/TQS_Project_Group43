package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import pt.ua.tqs.penedomove.payment.GatewayCharge.Pending;
import pt.ua.tqs.penedomove.payment.GatewayCharge.Refused;
import pt.ua.tqs.penedomove.payment.GatewayCharge.Succeeded;

/**
 * Takes the money of the pending charges left by trips and no-shows (US4.2) from the user's payment method, through
 * the {@link PaymentGateway}. Nothing is charged at booking: a charge only exists once a trip has ended or a booking
 * has expired or been cancelled late (Epic 8).
 *
 * <p>A charge is sent when {@link ChargePaymentListener} hears that it was created and, should that be missed (for
 * example the application restarted first), by {@link PaymentScheduler}, which also closes the payment window (BR8).
 * Both go through {@link #collect(String)}:
 * <ul>
 *   <li>Succeeded: the charge is paid.</li>
 *   <li>Refused: the charge stays pending until it is due, so that the user can still settle it (US4.3). It is not
 *       sent again here, neither by a repeated event nor by the scheduler: trying again, with a new idempotency key,
 *       is the job of US4.3.</li>
 *   <li>Waiting for the user's approval (MB WAY): the charge stays pending.</li>
 *   <li>No active payment method: nothing is sent and the charge stays pending; the scheduler sends it if the user
 *       adds a method before it is due.</li>
 * </ul>
 * Every request to the gateway is recorded as a {@link PaymentAttempt}, with the payment method used and the
 * gateway's transaction reference. Once the window closes, the charge becomes unpaid and its attempts still waiting
 * for approval expire; the user stays blocked (BR8).
 *
 * <p><b>Why the gateway is called while the charge is locked.</b> {@link #collect(String)} locks the charge's row,
 * checks that it is pending and was never sent (it has no attempt at all), calls the gateway and records the
 * attempt, all in one transaction. A second collection of the same charge, from a repeated event or from the
 * scheduler running at the same moment, waits for that lock and then finds the attempt, so it sends nothing: this is
 * what keeps a charge from being taken twice. The lock is held for the time of one gateway call, which with the
 * simulated sandbox is immediate.
 *
 * <p><b>Why the charge id is the idempotency key.</b> The gateway may take the money and the transaction then fail to
 * commit (the database goes away, for example). No attempt is recorded, so the charge is sent again later, with the
 * same key: a real provider recognises it and answers with the first result instead of charging again. The
 * stateless {@link SimulatedPaymentGateway} cannot do that and would charge again, which in a sandbox costs nothing.
 *
 * <p>Note for US4.3: the key is the charge id, so a provider would answer every later request for the same charge
 * with its first answer, a refusal included. Retrying a refused charge, with the same or another payment method,
 * needs a key of its own for each attempt.
 */
@Service
public class ChargePaymentService {

    /** What {@link #collect(String)} did with a charge. */
    public enum Outcome {
        /** The gateway took the money; the charge is paid. */
        PAID,
        /** The gateway refused; the charge stays pending. */
        REFUSED,
        /** The gateway waits for the user's approval; the charge stays pending. */
        AWAITING_APPROVAL,
        /** The user has no active payment method; nothing was sent. */
        NO_PAYMENT_METHOD,
        /** The charge was already sent, whatever the answer was (refusals included); nothing was sent again. */
        ALREADY_SENT,
        /** The charge does not exist or is no longer pending; nothing was sent. */
        NOT_PENDING,
        /** The charge is of zero; nothing was sent. */
        NOTHING_TO_PAY,
        /** The payment window has closed (BR8); nothing was sent, the charge is about to become unpaid. */
        OVERDUE
    }

    private static final Logger LOG= LoggerFactory.getLogger(ChargePaymentService.class);

    private final ChargeRepository charges;
    private final PaymentAttemptRepository attempts;
    private final PaymentMethodRepository methods;
    private final RevenueShareRepository revenue;
    private final PaymentGateway gateway;
    private final TransactionOperations transactions;
    private final Clock clock;

    public ChargePaymentService(ChargeRepository charges, PaymentAttemptRepository attempts,
            PaymentMethodRepository methods, RevenueShareRepository revenue, PaymentGateway gateway,
            TransactionOperations transactions, Clock clock) {
        this.charges= charges;
        this.attempts= attempts;
        this.methods= methods;
        this.revenue= revenue;
        this.gateway= gateway;
        this.transactions= transactions;
        this.clock= clock;
    }

    /**
     * Sends the charge to the user's payment method, if it is pending, more than zero, within its payment window and
     * was never sent before: a charge with any attempt, a refused one included, is left for US4.3. Joins the
     * caller's transaction, if any.
     *
     * @throws RuntimeException when the gateway fails; nothing is recorded and the transaction should roll back
     */
    @Transactional
    public Outcome collect(String chargeId) {
        return collectLocked(chargeId);
    }

    /**
     * The body of {@link #collect(String)}, which must run inside a transaction so that the charge's lock lasts until
     * the attempt is recorded. It carries no annotation on purpose: {@link #collectPending()} calls it from within
     * its own {@link TransactionOperations}, since calling the {@code @Transactional} method through {@code this}
     * would bypass Spring's proxy.
     */
    private Outcome collectLocked(String chargeId) {
        var found= charges.lock(chargeId);
        if (found.isEmpty() || found.get().status() != ChargeStatus.PENDING) {
            return Outcome.NOT_PENDING;
        }
        var charge= found.get();
        if (charge.amount().signum() <= 0) {
            return Outcome.NOTHING_TO_PAY;
        }
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!now.isBefore(charge.dueAt())) {
            return Outcome.OVERDUE;
        }
        if (attempts.hasAny(chargeId)) {
            return Outcome.ALREADY_SENT;
        }
        var method= methods.active(charge.accountId());
        if (method.isEmpty()) {
            LOG.info("Charge {} stays pending: the account has no payment method.", chargeId);
            return Outcome.NO_PAYMENT_METHOD;
        }
        var answer= gateway.charge(method.get().gatewayReference(), charge.amount(), chargeId);
        var status= switch (answer) {
            case Succeeded s -> PaymentAttemptStatus.SUCCEEDED;
            case Refused r -> PaymentAttemptStatus.REFUSED;
            case Pending p -> PaymentAttemptStatus.PENDING;
        };
        attempts.add(new PaymentAttempt(UUID.randomUUID().toString(), chargeId, method.get().id(),
                answer.transactionReference(), status, now));
        return switch (answer) {
            case Succeeded s -> {
                charges.markPaid(chargeId, now);
                revenue.record(chargeId, now);
                yield Outcome.PAID;
            }
            case Refused refused -> {
                // The reason has no column in payment_attempt; it is only logged, without the card or phone data.
                LOG.info("Charge {} was refused by the payment gateway ({}); it stays pending until {}.", chargeId,
                        refused.reason(), charge.dueAt());
                yield Outcome.REFUSED;
            }
            case Pending p -> Outcome.AWAITING_APPROVAL;
        };
    }

    /**
     * Sends every pending charge that was never sent and whose payment window is still open: the safety net for
     * charges whose event was missed. Each charge is collected in a transaction of its own, or in the caller's if
     * there is one; a failure is logged and the next charge is tried.
     *
     * @return how many charges were paid
     */
    public int collectPending() {
        var paid= 0;
        for (var chargeId : charges.pendingWithoutAttempt(clock.instant())) {
            try {
                if (transactions.execute(status -> collectLocked(chargeId)) == Outcome.PAID) {
                    paid++;
                }
            } catch (RuntimeException e) {
                LOG.warn("Charge {} could not be sent to the payment gateway ({}); it will be tried again.", chargeId,
                        e.getClass().getName());
            }
        }
        return paid;
    }

    /**
     * Closes the payment window of the pending charges that are due (BR8): their attempts still waiting for approval
     * expire and the charges become unpaid. The user stays blocked until they are settled.
     *
     * @return how many charges became unpaid
     */
    @Transactional
    public int expireOverdue() {
        var overdue= charges.lockOverdue(clock.instant());
        if (overdue.isEmpty()) {
            return 0;
        }
        attempts.expirePending(overdue);
        charges.markUnpaid(overdue);
        return overdue.size();
    }
}

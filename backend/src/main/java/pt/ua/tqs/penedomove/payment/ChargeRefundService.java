package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

/**
 * Gives the money of a paid charge back to the user and reverses the commission it left (US4.4). The charge's row is
 * locked for the whole refund, so that two refunds at once give the money back only once.
 */
@Service
class ChargeRefundService {

    private final ChargeRepository charges;
    private final PaymentAttemptRepository attempts;
    private final RevenueShareRepository revenue;
    private final PaymentGateway gateway;
    private final Clock clock;

    ChargeRefundService(ChargeRepository charges, PaymentAttemptRepository attempts, RevenueShareRepository revenue,
            PaymentGateway gateway, Clock clock) {
        this.charges= charges;
        this.attempts= attempts;
        this.revenue= revenue;
        this.gateway= gateway;
        this.clock= clock;
    }

    /**
     * Refunds the whole charge to the payment method that paid it.
     *
     * @throws RuntimeException when the gateway fails; nothing changes
     */
    @Transactional
    public RefundedCharge refund(String chargeId) {
        var charge= Uuids.parse(chargeId)
                .flatMap(id -> charges.lock(id.toString()))
                .orElseThrow(() -> ChargeException.notFound("Charge not found."));
        if (charge.status() == ChargeStatus.REFUNDED) {
            throw ChargeException.conflict("The charge was already refunded.");
        }
        if (charge.status() != ChargeStatus.PAID) {
            throw ChargeException.conflict("Only a paid charge can be refunded.");
        }
        var transaction= attempts.successfulReference(charge.id())
                .orElseThrow(() -> ChargeException.conflict("The payment of this charge was not found."));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        gateway.refund(transaction, charge.amount(), "refund-" + charge.id());
        charges.markRefunded(charge.id());
        revenue.reverse(charge.id(), now);
        return new RefundedCharge(charge.id(), charge.kind(), charge.amount(), ChargeStatus.REFUNDED, now);
    }
}

package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.persistence.Uuids;

/**
 * What the user still owes and paying it by hand (US4.3). {@link ChargePaymentService} already tries to take every
 * charge from the user's payment method as soon as it exists (US4.2); this is for the ones it could not take: the card
 * was refused, the user had no method yet, or the payment window closed first (BR8, the charge is then unpaid).
 *
 * <p>Each manual attempt is sent with an idempotency key of its own: the charge id is the key of the automatic
 * collection, and a provider answers a repeated key with the first answer, a refusal included.
 */
@Service
public class ChargeService {

    private final ChargeRepository charges;
    private final PaymentAttemptRepository attempts;
    private final PaymentMethodRepository methods;
    private final RevenueShareRepository revenue;
    private final PaymentGateway gateway;
    private final AccountRepository accounts;
    private final Clock clock;

    public ChargeService(ChargeRepository charges, PaymentAttemptRepository attempts, PaymentMethodRepository methods,
            RevenueShareRepository revenue, PaymentGateway gateway, AccountRepository accounts, Clock clock) {
        this.charges= charges;
        this.attempts= attempts;
        this.methods= methods;
        this.revenue= revenue;
        this.gateway= gateway;
        this.accounts= accounts;
        this.clock= clock;
    }

    /** The charges of the user that are pending or unpaid, oldest first. */
    @Transactional(readOnly= true)
    public List<OpenCharge> open(String email) {
        return charges.open(accountIdOf(email));
    }

    /**
     * Pays one of the user's open charges with the user's active payment method. A refused attempt is kept
     * ({@code noRollbackFor}), so that it shows in the charge's history.
     */
    @Transactional(noRollbackFor= ChargeException.class)
    public OpenCharge pay(String email, String chargeId) {
        var accountId= accountIdOf(email);
        var charge= Uuids.parse(chargeId)
                .flatMap(id -> charges.lock(id.toString()))
                .filter(found -> found.accountId().equals(accountId) && isOpen(found))
                .orElseThrow(() -> ChargeException.notFound("There is no charge to pay with this id."));
        var method= methods.active(accountId)
                .orElseThrow(() -> ChargeException.conflict("Add a payment method before paying."));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var answer= gateway.charge(method.gatewayReference(), charge.amount(), UUID.randomUUID().toString());
        var status= switch (answer) {
            case GatewayCharge.Succeeded s -> PaymentAttemptStatus.SUCCEEDED;
            case GatewayCharge.Refused r -> PaymentAttemptStatus.REFUSED;
            case GatewayCharge.Pending p -> PaymentAttemptStatus.PENDING;
        };
        attempts.add(new PaymentAttempt(UUID.randomUUID().toString(), charge.id(), method.id(),
                answer.transactionReference(), status, now));
        return switch (answer) {
            case GatewayCharge.Succeeded s -> {
                var shown= charges.open(accountId).stream().filter(open -> open.id().equals(charge.id())).findFirst()
                        .orElseThrow();
                charges.settle(charge.id(), now);
                revenue.record(charge.id(), now);
                yield shown.paid();
            }
            case GatewayCharge.Refused r -> throw ChargeException.refused(
                    "The payment was refused. Try again or change the payment method.");
            case GatewayCharge.Pending p -> throw ChargeException.conflict(
                    "The payment waits for your approval. Approve it and check again.");
        };
    }

    private static boolean isOpen(Charge charge) {
        return charge.status() == ChargeStatus.PENDING || charge.status() == ChargeStatus.UNPAID;
    }

    private String accountIdOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
    }
}

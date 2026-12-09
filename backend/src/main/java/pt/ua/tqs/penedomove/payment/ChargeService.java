package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;

@Service
public class ChargeService {

    private final ChargeRepository charges;
    private final PaymentMethodRepository methods;
    private final PaymentGateway gateway;
    private final AccountRepository accounts;
    private final Clock clock;

    public ChargeService(ChargeRepository charges, PaymentMethodRepository methods, PaymentGateway gateway,
            AccountRepository accounts, Clock clock) {
        this.charges= charges;
        this.methods= methods;
        this.gateway= gateway;
        this.accounts= accounts;
        this.clock= clock;
    }

    @Transactional(readOnly= true)
    public List<Charge> open(String email) {
        return charges.open(accountIdOf(email));
    }

    @Transactional(noRollbackFor= ChargeException.class)
    public Charge pay(String email, String chargeId) {
        var accountId= accountIdOf(email);
        var charge= charges.lockOpen(accountId, chargeId)
                .orElseThrow(() -> ChargeException.notFound("There is no charge to pay with this id."));
        var method= methods.active(accountId)
                .orElseThrow(() -> ChargeException.conflict("Add a payment method before paying."));
        var now= clock.instant();
        return switch (gateway.charge(method.gatewayReference(), charge.amount())) {
            case GatewayCharge.Paid paid -> {
                charges.addAttempt(charge.id(), method.id(), paid.reference(), true, now);
                charges.markPaid(charge.id(), now);
                yield charge.paid();
            }
            case GatewayCharge.Declined declined -> {
                charges.addAttempt(charge.id(), method.id(), null, false, now);
                throw ChargeException.refused("The payment was refused. Try again or change the payment method.");
            }
        };
    }

    private String accountIdOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
    }
}

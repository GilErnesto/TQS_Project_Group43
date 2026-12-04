package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

/**
 * Each user has at most one payment method. The card or phone data goes to the {@link PaymentGateway} and is
 * forgotten; PenedoMove keeps only the gateway's reference and label.
 */
@Service
public class PaymentMethodService {

    private final PaymentMethodRepository methods;
    private final PaymentGateway gateway;
    private final AccountRepository accounts;
    private final Clock clock;

    public PaymentMethodService(PaymentMethodRepository methods, PaymentGateway gateway, AccountRepository accounts,
            Clock clock) {
        this.methods= methods;
        this.gateway= gateway;
        this.accounts= accounts;
        this.clock= clock;
    }

    @Transactional(readOnly= true)
    public Optional<PaymentMethod> current(String email) {
        return methods.active(accountIdOf(email));
    }

    /**
     * Adds the user's payment method, or replaces the current one. The new method is registered with the gateway
     * first: when the gateway refuses it, nothing changes and the current method is kept.
     */
    @Transactional(noRollbackFor= PaymentMethodRefusedException.class)
    public PaymentMethod register(String email, PaymentMethodDetails details) {
        var accountId= accountIdOf(email);
        var accepted= switch (gateway.register(details)) {
            case Accepted a -> a;
            case Refused refused -> throw new PaymentMethodRefusedException(refused.reason());
        };
        var previous= methods.active(accountId);
        var now= clock.instant();
        previous.ifPresent(old -> methods.markRemoved(old.id(), now));
        var created= new PaymentMethod(UUID.randomUUID().toString(), accountId, details.type(),
                accepted.reference(), accepted.label(), now);
        methods.add(created);
        previous.ifPresent(old -> gateway.remove(old.gatewayReference()));
        return created;
    }

    /** Removes the user's payment method, if there is one. */
    @Transactional
    public void remove(String email) {
        methods.active(accountIdOf(email)).ifPresent(method -> {
            methods.markRemoved(method.id(), clock.instant());
            gateway.remove(method.gatewayReference());
        });
    }

    /**
     * Whether the account can book (Epic 8): it has a payment method registered with the gateway and not removed.
     * Card expiry is not stored, so a card that expired after it was registered still counts until the gateway
     * refuses a charge.
     */
    @Transactional(readOnly= true)
    public boolean hasValidPaymentMethod(String accountId) {
        return methods.active(accountId).isPresent();
    }

    private String accountIdOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
    }
}

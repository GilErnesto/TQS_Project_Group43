package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

/**
 * Each user has at most one payment method. The card or phone data goes to the {@link PaymentGateway} and is
 * forgotten; PenedoMove keeps only the gateway's reference and label.
 *
 * <p>The database and the gateway are kept in step around each transaction: a reference is removed from the gateway
 * only after the transaction that stops using it has committed, and a reference the gateway accepted is removed again
 * if its transaction rolls back. A gateway failure at that point is logged, never thrown, because the transaction has
 * already ended.
 */
@Service
public class PaymentMethodService {

    private static final Logger LOG= LoggerFactory.getLogger(PaymentMethodService.class);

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
     * first: when the gateway refuses it, nothing changes and the current method is kept. The account is then locked
     * until the end of the transaction, so that two requests of the same user replace the method one after the
     * other instead of both adding one.
     *
     * @throws PaymentMethodConflictException when the database still finds a second active method; the transaction
     *         rolls back and the new reference is removed from the gateway.
     */
    @Transactional(noRollbackFor= PaymentMethodRefusedException.class)
    public PaymentMethod register(String email, PaymentMethodDetails details) {
        var accountId= accountIdOf(email);
        var accepted= switch (gateway.register(details)) {
            case Accepted a -> a;
            case Refused refused -> throw new PaymentMethodRefusedException(refused.reason());
        };
        removeFromGatewayIfRolledBack(accepted.reference());
        methods.lockAccount(accountId);
        var previous= methods.active(accountId);
        var now= clock.instant();
        previous.ifPresent(old -> methods.markRemoved(old.id(), now));
        var created= new PaymentMethod(UUID.randomUUID().toString(), accountId, details.type(),
                accepted.reference(), accepted.label(), now);
        try {
            methods.add(created);
        } catch (DuplicateKeyException e) {
            throw new PaymentMethodConflictException();
        }
        previous.ifPresent(old -> removeFromGatewayAfterCommit(old.gatewayReference()));
        return created;
    }

    /** Removes the user's payment method, if there is one; the gateway forgets it once the removal is committed. */
    @Transactional
    public void remove(String email) {
        methods.active(accountIdOf(email)).ifPresent(method -> {
            methods.markRemoved(method.id(), clock.instant());
            removeFromGatewayAfterCommit(method.gatewayReference());
        });
    }

    /**
     * Whether the account can book (Epic 8): it has a payment method that is registered and active, that is, stored
     * and not removed. Nothing more is checked: card expiry is not stored (AC3 of US4.1), so a card that expired after
     * it was registered still counts until a charge is refused (US8.2, US4.3).
     */
    @Transactional(readOnly= true)
    public boolean hasValidPaymentMethod(String accountId) {
        return methods.active(accountId).isPresent();
    }

    private void removeFromGatewayAfterCommit(String reference) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                removeFromGateway(reference, "after commit");
            }
        });
    }

    private void removeFromGatewayIfRolledBack(String reference) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    removeFromGateway(reference, "after rollback");
                }
            }
        });
    }

    /**
     * The transaction is over, so a failure can only be reported. Only the reference, which says nothing about the
     * card or the phone, and the type of the error are logged: the error's message may carry what the gateway was
     * sent.
     */
    private void removeFromGateway(String reference, String when) {
        try {
            gateway.remove(reference);
        } catch (RuntimeException e) {
            LOG.warn("The payment gateway could not remove {} {} ({}); remove it by hand.", reference, when,
                    e.getClass().getName());
        }
    }

    private String accountIdOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
    }
}

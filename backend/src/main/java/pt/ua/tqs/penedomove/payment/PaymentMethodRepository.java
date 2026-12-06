package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.util.Optional;

public interface PaymentMethodRepository {

    /**
     * Locks the account's row until the end of the current transaction, so that the payment method changes of one
     * user run one at a time.
     */
    void lockAccount(String accountId);

    /** The account's payment method that has not been removed, if any. */
    Optional<PaymentMethod> active(String accountId);

    void add(PaymentMethod method);

    void markRemoved(String id, Instant at);
}

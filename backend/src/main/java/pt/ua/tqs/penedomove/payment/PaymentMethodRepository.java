package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.util.Optional;

public interface PaymentMethodRepository {

    /** The account's payment method that has not been removed, if any. */
    Optional<PaymentMethod> active(String accountId);

    void add(PaymentMethod method);

    void markRemoved(String id, Instant at);
}

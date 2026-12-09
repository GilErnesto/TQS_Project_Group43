package pt.ua.tqs.penedomove.payment;

import java.util.Collection;

public interface PaymentAttemptRepository {

    void add(PaymentAttempt attempt);

    /** Whether the charge was ever sent to the gateway, whatever the answer: then it must not be sent again. */
    boolean hasAny(String chargeId);

    /**
     * Marks as expired the attempts of these charges that still wait for the user's approval.
     *
     * @return how many attempts expired
     */
    int expirePending(Collection<String> chargeIds);
}

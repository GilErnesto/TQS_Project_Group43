package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ChargeRepository {

    /** Stores a pending charge and returns its id. */
    String add(NewCharge charge);

    /**
     * Whether the account still owes money: a charge that is pending or unpaid. While it does, the user cannot book
     * or start a trip (BR8).
     */
    boolean hasOpenCharges(String accountId);

    /** The account's charges that are pending or unpaid, oldest first. */
    List<Charge> open(String accountId);

    /** One open charge of the account, locked until the end of the transaction so it is paid only once. */
    Optional<Charge> lockOpen(String accountId, String chargeId);

    void markPaid(String chargeId, Instant at);

    void addAttempt(String chargeId, String paymentMethodId, String gatewayReference, boolean succeeded, Instant at);
}

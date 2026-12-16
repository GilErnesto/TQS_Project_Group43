package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.util.Collection;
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

    /** Reads the charge and locks its row until the end of the current transaction. */
    Optional<Charge> lock(String chargeId);

    /** Marks a pending charge as paid at the given time. */
    void markPaid(String chargeId, Instant at);

    /** The account's charges that are pending or unpaid, oldest first. */
    List<OpenCharge> open(String accountId);

    /** Marks a pending or unpaid charge as paid at the given time: the user settled it by hand (US4.3). */
    void settle(String chargeId, Instant at);

    /** Marks a paid charge as refunded. */
    void markRefunded(String chargeId);

    /** Pending charges whose payment window is still open at {@code now} and that were never sent to the gateway. */
    List<String> pendingWithoutAttempt(Instant now);

    /**
     * Locks the pending charges whose payment window has closed at {@code now} (BR8): {@code due_at} is not after it.
     *
     * @return their ids
     */
    List<String> lockOverdue(Instant now);

    /** Marks these charges as unpaid, those of them that are still pending. */
    void markUnpaid(Collection<String> chargeIds);
}

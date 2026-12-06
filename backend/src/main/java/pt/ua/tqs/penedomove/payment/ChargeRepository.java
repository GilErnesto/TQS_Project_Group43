package pt.ua.tqs.penedomove.payment;

public interface ChargeRepository {

    /** Stores a pending charge and returns its id. */
    String add(NewCharge charge);

    /**
     * Whether the account still owes money: a charge that is pending or unpaid. While it does, the user cannot book
     * or start a trip (BR8).
     */
    boolean hasOpenCharges(String accountId);
}

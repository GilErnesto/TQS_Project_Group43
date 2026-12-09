package pt.ua.tqs.penedomove.payment;

/**
 * The payment gateway's answer to a charge. Every answer carries the gateway's reference of the transaction, which
 * says nothing about the card or the phone number.
 */
public sealed interface GatewayCharge {

    String transactionReference();

    /** The money was taken. */
    record Succeeded(String transactionReference) implements GatewayCharge {
    }

    /** The provider refused to take the money. */
    record Refused(String transactionReference, RefusalReason reason) implements GatewayCharge {
    }

    /** The charge waits for the user's approval, as in MB WAY. */
    record Pending(String transactionReference) implements GatewayCharge {
    }
}

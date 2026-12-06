package pt.ua.tqs.penedomove.payment;

/** Why the payment gateway refused to register a payment method. */
public enum RefusalReason {

    INVALID_CARD_NUMBER("The card number is not valid."),
    CARD_EXPIRED("The card has expired."),
    CARD_DECLINED("The card was declined by the payment sandbox."),
    MB_WAY_DECLINED("The MB WAY number was declined by the payment sandbox.");

    private final String message;

    RefusalReason(String message) {
        this.message= message;
    }

    public String message() {
        return message;
    }
}

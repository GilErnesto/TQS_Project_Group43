package pt.ua.tqs.penedomove.payment;

/** The payment gateway refused the payment method; the previous one, if any, is kept. */
public class PaymentMethodRefusedException extends RuntimeException {

    private final RefusalReason reason;

    public PaymentMethodRefusedException(RefusalReason reason) {
        super(reason.message());
        this.reason= reason;
    }

    public RefusalReason reason() {
        return reason;
    }
}

package pt.ua.tqs.penedomove.payment;

/** Payment method data that is missing or malformed. The message is fixed text and never contains the data. */
public class InvalidPaymentMethodException extends RuntimeException {

    public InvalidPaymentMethodException(String message) {
        super(message);
    }
}

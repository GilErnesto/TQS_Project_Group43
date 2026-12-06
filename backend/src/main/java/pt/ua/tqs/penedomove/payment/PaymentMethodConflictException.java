package pt.ua.tqs.penedomove.payment;

/**
 * Another request changed the user's payment method at the same time; nothing was changed by this one. With the
 * account locked during each change this should not happen, but the database index is the last guard.
 */
public class PaymentMethodConflictException extends RuntimeException {

    public PaymentMethodConflictException() {
        super("Your payment method was changed by another request at the same time. Try again.");
    }
}

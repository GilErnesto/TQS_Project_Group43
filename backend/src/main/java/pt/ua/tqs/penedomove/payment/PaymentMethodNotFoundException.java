package pt.ua.tqs.penedomove.payment;

class PaymentMethodNotFoundException extends RuntimeException {

    PaymentMethodNotFoundException() {
        super("No payment method registered.");
    }
}

package pt.ua.tqs.penedomove.payment;

import java.util.regex.Pattern;

/**
 * Body of PUT /api/user/payment-method. Only the fields of the chosen type are used. Deliberately checked by hand,
 * not with Bean Validation: Spring logs rejected values of failed constraints, and these must never reach the logs.
 * For the same reason every field is text: a JSON number is still accepted, but Jackson never fails on a type
 * mismatch, whose message would repeat the value (for example a card number typed in the expiry month).
 * {@link #toString()} shows the type only.
 */
record PaymentMethodRequest(String type, String cardNumber, String expiryMonth, String expiryYear, String cvc,
        String phoneNumber) {

    private static final Pattern MONTH= Pattern.compile("\\d{1,2}");
    private static final Pattern YEAR= Pattern.compile("\\d{4}");

    PaymentMethodDetails toDetails() {
        return switch (typeOrNull()) {
            case CARD -> card();
            case MB_WAY -> new MbWayDetails(phoneNumber);
            case WALLET, PAYPAL -> throw new InvalidPaymentMethodException(
                    "The payment method type " + type + " is not supported yet.");
            case null -> throw new InvalidPaymentMethodException("The payment method type must be CARD or MB_WAY.");
        };
    }

    private CardDetails card() {
        if (expiryMonth == null || expiryYear == null) {
            throw new InvalidPaymentMethodException("The expiry month and year are required.");
        }
        if (!MONTH.matcher(expiryMonth).matches()) {
            throw new InvalidPaymentMethodException("The expiry month must be between 1 and 12.");
        }
        if (!YEAR.matcher(expiryYear).matches()) {
            throw new InvalidPaymentMethodException("The expiry year must have four digits.");
        }
        return new CardDetails(cardNumber, Integer.parseInt(expiryMonth), Integer.parseInt(expiryYear), cvc);
    }

    private PaymentMethodType typeOrNull() {
        for (var known : PaymentMethodType.values()) {
            if (known.name().equals(type)) {
                return known;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return "PaymentMethodRequest[type=" + type + "]";
    }
}

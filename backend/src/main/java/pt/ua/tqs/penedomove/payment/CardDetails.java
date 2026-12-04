package pt.ua.tqs.penedomove.payment;

import java.util.regex.Pattern;

/**
 * A card as typed by the user. Only its format is checked here; whether the card is usable (Luhn check, expiry,
 * declines) is the payment gateway's decision. Exception messages and {@link #toString()} never contain the data.
 */
public record CardDetails(String number, int expiryMonth, int expiryYear, String cvc) implements PaymentMethodDetails {

    private static final Pattern NUMBER= Pattern.compile("\\d{12,19}");
    private static final Pattern CVC= Pattern.compile("\\d{3,4}");

    public CardDetails {
        if (number == null || !NUMBER.matcher(number).matches()) {
            throw new InvalidPaymentMethodException("The card number must have 12 to 19 digits.");
        }
        if (expiryMonth < 1 || expiryMonth > 12) {
            throw new InvalidPaymentMethodException("The expiry month must be between 1 and 12.");
        }
        if (expiryYear < 1000 || expiryYear > 9999) {
            throw new InvalidPaymentMethodException("The expiry year must have four digits.");
        }
        if (cvc == null || !CVC.matcher(cvc).matches()) {
            throw new InvalidPaymentMethodException("The CVC must have 3 or 4 digits.");
        }
    }

    @Override
    public PaymentMethodType type() {
        return PaymentMethodType.CARD;
    }

    public String lastFourDigits() {
        return number.substring(number.length() - 4);
    }

    @Override
    public String toString() {
        return "CardDetails[number=•••• " + lastFourDigits() + "]";
    }
}

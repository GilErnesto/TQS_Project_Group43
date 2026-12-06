package pt.ua.tqs.penedomove.payment;

import java.util.regex.Pattern;

/**
 * An MB WAY phone number: a Portuguese mobile number, 9 digits starting with 9. Exception messages and
 * {@link #toString()} never contain the number.
 */
public record MbWayDetails(String phoneNumber) implements PaymentMethodDetails {

    private static final Pattern PHONE= Pattern.compile("9\\d{8}");

    public MbWayDetails {
        if (phoneNumber == null || !PHONE.matcher(phoneNumber).matches()) {
            throw new InvalidPaymentMethodException("The MB WAY number must have 9 digits and start with 9.");
        }
    }

    @Override
    public PaymentMethodType type() {
        return PaymentMethodType.MB_WAY;
    }

    public String lastThreeDigits() {
        return phoneNumber.substring(phoneNumber.length() - 3);
    }

    @Override
    public String toString() {
        return "MbWayDetails[phoneNumber=•••• " + lastThreeDigits() + "]";
    }
}

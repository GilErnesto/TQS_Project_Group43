package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.UUID;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

/**
 * Payment sandbox simulated inside the application, so that no real money or provider account is needed during the project. It is
 * the default adapter ({@code penedomove.payment.gateway=simulated}); a Stripe test-mode adapter can replace it behind
 * {@link PaymentGateway} without changing {@link PaymentMethodService}.
 *
 * <p>Rules of the sandbox:
 * <ul>
 *   <li>Card: refused when the number fails the Luhn check ({@link RefusalReason#INVALID_CARD_NUMBER}), when the
 *       expiry month is in the past, a card being valid until the end of that month
 *       ({@link RefusalReason#CARD_EXPIRED}), and for the test card {@value #DECLINED_CARD}
 *       ({@link RefusalReason#CARD_DECLINED}). Any other card, such as 4242424242424242, is accepted.</li>
 *   <li>Card label: brand and last four digits, for example "Visa •••• 4242". Brands: Visa (starts with 4),
 *       Mastercard (51-55 and 2221-2720), American Express (34 and 37); any other number shows as "Card".</li>
 *   <li>MB WAY: {@value #DECLINED_MB_WAY} is refused ({@link RefusalReason#MB_WAY_DECLINED}); any other Portuguese
 *       mobile number is accepted. Label: "MB WAY" and the last three digits, for example "MB WAY •••• 000".</li>
 *   <li>Reference: "sim_pm_" followed by a random UUID; it says nothing about the card or the phone number.</li>
 *   <li>Removal: idempotent. Any reference that starts with "sim_pm_" is accepted, whether this sandbox issued it,
 *       already removed it, or never saw it; any other reference, null or empty included, is a programming error
 *       ({@link IllegalArgumentException}).</li>
 * </ul>
 * The sandbox keeps no state: it remembers neither the registered nor the removed references, so a restart changes
 * nothing. Tests that need to know what was registered or removed wrap it in a recording gateway of their own. Like a
 * real provider, the sandbox never logs the card number, the expiry date, the CVC or the phone number.
 *
 * <p>Created by {@link PaymentGatewayConfiguration}.
 */
public class SimulatedPaymentGateway implements PaymentGateway {

    static final String DECLINED_CARD= "4000000000000002";
    static final String DECLINED_MB_WAY= "910000000";
    private static final String REFERENCE_PREFIX= "sim_pm_";
    private static final String CHARGE_PREFIX= "sim_ch_";
    private static final String MASK= " •••• ";

    private final Clock clock;

    public SimulatedPaymentGateway(Clock clock) {
        this.clock= clock;
    }

    @Override
    public GatewayRegistration register(PaymentMethodDetails details) {
        return switch (details) {
            case CardDetails card -> registerCard(card);
            case MbWayDetails mbWay -> registerMbWay(mbWay);
        };
    }

    @Override
    public void remove(String reference) {
        if (reference == null || !reference.startsWith(REFERENCE_PREFIX)) {
            throw new IllegalArgumentException("Not a payment sandbox reference.");
        }
    }

    @Override
    public GatewayCharge charge(String methodReference, BigDecimal amount) {
        if (methodReference == null || !methodReference.startsWith(REFERENCE_PREFIX)) {
            throw new IllegalArgumentException("Not a payment sandbox reference.");
        }
        return new GatewayCharge.Paid(CHARGE_PREFIX + UUID.randomUUID());
    }

    private GatewayRegistration registerCard(CardDetails card) {
        if (!passesLuhnCheck(card.number())) {
            return new Refused(RefusalReason.INVALID_CARD_NUMBER);
        }
        if (YearMonth.of(card.expiryYear(), card.expiryMonth()).isBefore(YearMonth.now(clock))) {
            return new Refused(RefusalReason.CARD_EXPIRED);
        }
        if (DECLINED_CARD.equals(card.number())) {
            return new Refused(RefusalReason.CARD_DECLINED);
        }
        return accept(brandOf(card.number()) + MASK + card.lastFourDigits());
    }

    private GatewayRegistration registerMbWay(MbWayDetails mbWay) {
        if (DECLINED_MB_WAY.equals(mbWay.phoneNumber())) {
            return new Refused(RefusalReason.MB_WAY_DECLINED);
        }
        return accept("MB WAY" + MASK + mbWay.lastThreeDigits());
    }

    private Accepted accept(String label) {
        return new Accepted(REFERENCE_PREFIX + UUID.randomUUID(), label);
    }

    private static boolean passesLuhnCheck(String number) {
        var sum= 0;
        var doubled= false;
        for (var i= number.length() - 1; i >= 0; i--) {
            var digit= number.charAt(i) - '0';
            if (doubled) {
                digit*= 2;
                if (digit > 9) {
                    digit-= 9;
                }
            }
            sum+= digit;
            doubled= !doubled;
        }
        return sum % 10 == 0;
    }

    private static String brandOf(String number) {
        if (number.startsWith("4")) {
            return "Visa";
        }
        var firstTwo= Integer.parseInt(number.substring(0, 2));
        var firstFour= Integer.parseInt(number.substring(0, 4));
        if ((firstTwo >= 51 && firstTwo <= 55) || (firstFour >= 2221 && firstFour <= 2720)) {
            return "Mastercard";
        }
        if (firstTwo == 34 || firstTwo == 37) {
            return "American Express";
        }
        return "Card";
    }
}

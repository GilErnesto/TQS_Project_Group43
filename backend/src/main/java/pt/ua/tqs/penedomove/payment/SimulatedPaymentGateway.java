package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import java.time.YearMonth;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

/**
 * Payment sandbox simulated in memory, so that no real money or provider account is needed during the project. It is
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
 * </ul>
 * Registered references are kept in memory only, so they are lost when the application restarts. Like a real
 * provider, the sandbox never logs the card number, the expiry date, the CVC or the phone number.
 */
@Component
@ConditionalOnProperty(name= "penedomove.payment.gateway", havingValue= "simulated", matchIfMissing= true)
public class SimulatedPaymentGateway implements PaymentGateway {

    static final String DECLINED_CARD= "4000000000000002";
    static final String DECLINED_MB_WAY= "910000000";
    private static final String REFERENCE_PREFIX= "sim_pm_";
    private static final String MASK= " •••• ";

    private final Clock clock;
    private final Set<String> registered= ConcurrentHashMap.newKeySet();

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
        registered.remove(reference);
    }

    /** Whether the sandbox holds the reference: registered and not removed since. */
    public boolean isRegistered(String reference) {
        return registered.contains(reference);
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
        var reference= REFERENCE_PREFIX + UUID.randomUUID();
        registered.add(reference);
        return new Accepted(reference, label);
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

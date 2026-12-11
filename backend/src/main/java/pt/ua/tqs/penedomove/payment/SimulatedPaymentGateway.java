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
 *   <li>Reference: "sim_pm_" followed by a random UUID; it says nothing about the card or the phone number. The
 *       two charge test numbers below are accepted like any other, but their reference carries how a charge to them
 *       behaves ("sim_pm_decline_" or "sim_pm_pending_" and a UUID), since the sandbox keeps neither the number nor
 *       the reference. For the rest of the application the reference stays opaque.</li>
 *   <li>Charge: answers with "sim_tx_" and a random UUID as the transaction reference, whatever the result.
 *       <ul>
 *         <li>Card: charged, except the test card {@value #CHARGE_DECLINED_CARD}, which registers but whose charges
 *             are refused ({@link RefusalReason#CARD_DECLINED}), like Stripe's test card of the same number.</li>
 *         <li>MB WAY: in the sandbox the user approves at once, so the charge succeeds; except the test number
 *             {@value #NEVER_APPROVING_MB_WAY}, which registers but never approves: its charges stay pending.</li>
 *         <li>The reference must come from this sandbox, the amount must be more than zero and the idempotency key
 *             must not be blank; anything else is a programming error ({@link IllegalArgumentException}).</li>
 *         <li>Having no state, the sandbox cannot recognise an idempotency key it has seen: it charges again. A real
 *             provider would not; PenedoMove itself never sends a charge a second time
 *             ({@link ChargePaymentService}).</li>
 *       </ul></li>
 *   <li>Refund: always accepted for a transaction of this sandbox ("sim_tx_"), with an amount of more than zero and an
 *       idempotency key; anything else is a programming error ({@link IllegalArgumentException}).</li>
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
    static final String CHARGE_DECLINED_CARD= "4000000000000341";
    static final String NEVER_APPROVING_MB_WAY= "910000001";
    private static final String REFERENCE_PREFIX= "sim_pm_";
    private static final String DECLINING_PREFIX= REFERENCE_PREFIX + "decline_";
    private static final String NEVER_APPROVING_PREFIX= REFERENCE_PREFIX + "pending_";
    private static final String TRANSACTION_PREFIX= "sim_tx_";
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
        requireSandboxReference(reference);
    }

    @Override
    public GatewayCharge charge(String reference, BigDecimal amount, String idempotencyKey) {
        requireSandboxReference(reference);
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount to charge must be more than zero.");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("A charge needs an idempotency key.");
        }
        var transaction= TRANSACTION_PREFIX + UUID.randomUUID();
        if (reference.startsWith(DECLINING_PREFIX)) {
            return new GatewayCharge.Refused(transaction, RefusalReason.CARD_DECLINED);
        }
        if (reference.startsWith(NEVER_APPROVING_PREFIX)) {
            return new GatewayCharge.Pending(transaction);
        }
        return new GatewayCharge.Succeeded(transaction);
    }

    @Override
    public void refund(String transactionReference, BigDecimal amount, String idempotencyKey) {
        if (transactionReference == null || !transactionReference.startsWith(TRANSACTION_PREFIX)) {
            throw new IllegalArgumentException("Not a payment sandbox transaction.");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount to refund must be more than zero.");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("A refund needs an idempotency key.");
        }
    }

    private static void requireSandboxReference(String reference) {
        if (reference == null || !reference.startsWith(REFERENCE_PREFIX)) {
            throw new IllegalArgumentException("Not a payment sandbox reference.");
        }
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
        var prefix= CHARGE_DECLINED_CARD.equals(card.number()) ? DECLINING_PREFIX : REFERENCE_PREFIX;
        return accept(prefix, brandOf(card.number()) + MASK + card.lastFourDigits());
    }

    private GatewayRegistration registerMbWay(MbWayDetails mbWay) {
        if (DECLINED_MB_WAY.equals(mbWay.phoneNumber())) {
            return new Refused(RefusalReason.MB_WAY_DECLINED);
        }
        var prefix= NEVER_APPROVING_MB_WAY.equals(mbWay.phoneNumber()) ? NEVER_APPROVING_PREFIX : REFERENCE_PREFIX;
        return accept(prefix, "MB WAY" + MASK + mbWay.lastThreeDigits());
    }

    private static Accepted accept(String prefix, String label) {
        return new Accepted(prefix + UUID.randomUUID(), label);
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

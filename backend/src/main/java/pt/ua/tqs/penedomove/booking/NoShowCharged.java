package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;

/**
 * Published when a booking expired without the trip starting and its no-show fee was left as a pending charge (US8.1,
 * BR4). The payments epic (US4.2) charges it to the user's payment method. Not published when the fee is 0.
 */
public record NoShowCharged(String bookingId, String accountId, String chargeId, BigDecimal amount) {
}

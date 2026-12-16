package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;

/**
 * Published when a trip ends, after its pending charge was created (US8.2). The payments epic (US4.2) charges it to
 * the user's payment method. {@code chargeId} is null when the trip cost nothing.
 */
public record TripEnded(String tripId, String accountId, String chargeId, BigDecimal amount) {
}

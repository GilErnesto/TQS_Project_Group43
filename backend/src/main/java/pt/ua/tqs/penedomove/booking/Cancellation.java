package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Instant;

/** A booking the user cancelled, with the no-show fee charged for it: zero when cancelled in time (BR5). */
public record Cancellation(String bookingId, String vehicleCode, Instant cancelledAt, BigDecimal fee) {
}

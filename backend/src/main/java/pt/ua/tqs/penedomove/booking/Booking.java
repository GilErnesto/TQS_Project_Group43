package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.UserProfile;

/**
 * A vehicle held for a user at a hub. The rule set and the profile are fixed when the booking is made, so later
 * changes to the client's rules do not apply to it (US8.6).
 */
public record Booking(
        String id,
        String accountId,
        String vehicleCode,
        String hubCode,
        String ruleSetId,
        UserProfile profile,
        BookingStatus status,
        Instant bookedAt,
        Instant holdUntil) {
}

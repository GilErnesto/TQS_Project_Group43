package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.UserProfile;

/**
 * A trip, from the hub where it started to the hub where it ended. It keeps the rule set and profile of its booking.
 * The end hub, end time and fare are null while it is active.
 */
public record Trip(
        String id,
        String accountId,
        String bookingId,
        String vehicleCode,
        String ruleSetId,
        UserProfile profile,
        String startHubCode,
        TripStatus status,
        Instant startedAt,
        String endHubCode,
        Instant endedAt,
        Fare fare) {

    Trip ended(String hubCode, Instant at, Fare finalFare) {
        return new Trip(id, accountId, bookingId, vehicleCode, ruleSetId, profile, startHubCode, TripStatus.ENDED,
                startedAt, hubCode, at, finalFare);
    }
}

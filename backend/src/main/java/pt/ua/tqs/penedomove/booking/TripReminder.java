package pt.ua.tqs.penedomove.booking;

import java.time.Instant;

/** An active trip that is close to its maximum duration and whose user has not been told yet. */
record TripReminder(String tripId, String accountId, String vehicleCode, Instant maximumAt) {
}

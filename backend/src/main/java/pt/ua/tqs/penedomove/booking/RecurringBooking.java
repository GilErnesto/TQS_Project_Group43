package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Bookings a user asked to be made on their behalf, on the same days and at the same time every week, at a hub (US8.4).
 * {@code vehicleType} is null when any type the user may use will do. Occurrences up to {@code handledUntil} were
 * already booked or skipped; before the first one, it is when the user gave their consent or resumed.
 */
public record RecurringBooking(
        String id,
        String accountId,
        String email,
        String hubCode,
        VehicleType vehicleType,
        WeeklySchedule schedule,
        RecurringStatus status,
        Instant handledUntil) {
}

package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

interface RecurringBookingRepository {

    /**
     * Stores a new active recurring booking with the consent given now.
     *
     * @return it, or empty if the hub does not exist or was removed
     */
    Optional<RecurringBooking> add(String accountId, String hubCode, VehicleType vehicleType, WeeklySchedule schedule,
            Instant consentGivenAt);

    /** The user's recurring bookings that were not deleted, oldest first. */
    List<RecurringBooking> listOf(String accountId);

    Optional<RecurringBooking> find(String id, String accountId);

    /** Changes the status; when given, {@code handledUntil} is moved there too. */
    void setStatus(String id, RecurringStatus status, Instant handledUntil);

    List<String> activeIds();

    /** Locks an active recurring booking until the end of the transaction, skipping it if another run holds it. */
    Optional<RecurringBooking> lockIfActive(String id);

    void handledUntil(String id, Instant start);

    /** Codes of the available vehicles at the hub with at least the given battery, of the type if given, fullest first. */
    List<String> availableAt(String hubCode, VehicleType type, int minimumBattery);

    void link(String bookingId, String recurringBookingId);
}

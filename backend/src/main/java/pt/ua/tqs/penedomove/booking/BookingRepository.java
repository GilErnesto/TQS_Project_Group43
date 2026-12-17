package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface BookingRepository {

    /** The client's rule set in force, the one new bookings follow. */
    Optional<RuleSet> currentRuleSet(String clientId);

    Optional<RuleSet> ruleSet(String id);

    void add(Booking booking);

    Optional<Booking> activeOf(String accountId);

    Optional<Booking> activeForVehicle(String vehicleCode);

    /** Locks the booking row until the end of the transaction, if it is still active. */
    Optional<Booking> lockIfActive(String id);

    /** Active bookings whose hold ended at or before the given instant, by the end of the hold and then by id. */
    List<Booking> holdEndedBy(Instant at);

    /** Ends an active booking with the given status. */
    void close(String id, BookingStatus status, Instant at);

    boolean hasActiveTrip(String accountId);
}

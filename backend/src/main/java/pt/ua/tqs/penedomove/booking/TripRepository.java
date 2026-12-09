package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

interface TripRepository {

    void add(Trip trip);

    Optional<Trip> activeOf(String accountId);

    /** Locks the trip row until the end of the transaction, if it is still active. */
    Optional<Trip> lockIfActive(String id);

    /** Stores the end hub, end time and fare of a trip that ended. */
    void end(Trip trip);

    /** The client's price per minute for the vehicle type and profile, in the given rule set. */
    Optional<BigDecimal> tariff(String ruleSetId, VehicleType type, UserProfile profile);

    /** Active trips whose maximum duration ends at or before {@code by}, and whose user was not reminded yet. */
    List<TripReminder> toRemind(Instant by);

    void markReminded(String tripId, Instant at);

    /** The account's ended trips that started in [from, to), newest first. */
    List<PastTrip> endedBetween(String accountId, Instant from, Instant to);
}

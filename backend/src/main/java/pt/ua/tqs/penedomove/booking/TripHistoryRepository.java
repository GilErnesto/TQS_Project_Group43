package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import java.util.List;

interface TripHistoryRepository {

    /** The account's ended trips that started in [from, to), newest first. */
    List<TripHistory.PastTrip> endedTrips(String accountId, Instant from, Instant to);

    /** The account's no-show fees charged in [from, to), newest first. Refunded fees are left out. */
    List<TripHistory.NoShowFee> noShowFees(String accountId, Instant from, Instant to);
}

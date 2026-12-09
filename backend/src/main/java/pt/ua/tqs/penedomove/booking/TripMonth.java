package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.util.List;

/** The user's ended trips of one month in Lisbon time, newest first, with their totals (US8.5). */
public record TripMonth(String month, List<PastTrip> trips, int totalTrips, BigDecimal totalCharged) {
}

package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * A user's month of use (US8.5): the trips that started in the month and the no-show fees charged in it, with their
 * totals. {@code totalCharged} is everything charged in the month, trips and no-show fees together.
 */
public record TripHistory(
        YearMonth month,
        List<PastTrip> trips,
        List<NoShowFee> noShowFees,
        int tripCount,
        BigDecimal tripsTotal,
        BigDecimal noShowFeesTotal,
        BigDecimal totalCharged) {

    public static TripHistory of(YearMonth month, List<PastTrip> trips, List<NoShowFee> noShowFees) {
        var tripsTotal= trips.stream().map(PastTrip::finalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var feesTotal= noShowFees.stream().map(NoShowFee::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TripHistory(month, trips, noShowFees, trips.size(), tripsTotal, feesTotal, tripsTotal.add(feesTotal));
    }

    /** An ended trip with its receipt. */
    public record PastTrip(
            String id,
            Instant startedAt,
            Instant endedAt,
            String startHubCode,
            String endHubCode,
            String vehicleCode,
            VehicleType vehicleType,
            int billedMinutes,
            int overtimeMinutes,
            BigDecimal overtimeAmount,
            BigDecimal finalAmount) {
    }

    /** The fee charged for a booking that expired, or was cancelled late, without a trip. */
    public record NoShowFee(String bookingId, String vehicleCode, String hubCode, Instant chargedAt, BigDecimal amount) {
    }
}

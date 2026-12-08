package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A trip as the user sees it. When it has ended, it is also the receipt: minutes billed, tariff, overtime and the
 * final charge.
 */
record TripResponse(
        String id,
        String vehicleCode,
        TripStatus status,
        String startHubCode,
        Instant startedAt,
        String endHubCode,
        Instant endedAt,
        Integer billedMinutes,
        Integer overtimeMinutes,
        BigDecimal pricePerMinute,
        BigDecimal overtimeRatePerMinute,
        BigDecimal normalAmount,
        BigDecimal overtimeAmount,
        BigDecimal finalAmount) {

    static TripResponse of(Trip trip) {
        var fare= trip.fare();
        return new TripResponse(trip.id(), trip.vehicleCode(), trip.status(), trip.startHubCode(), trip.startedAt(),
                trip.endHubCode(), trip.endedAt(),
                fare == null ? null : fare.billedMinutes(),
                fare == null ? null : fare.overtimeMinutes(),
                fare == null ? null : fare.pricePerMinute(),
                fare == null ? null : fare.overtimeRatePerMinute(),
                fare == null ? null : fare.normalAmount(),
                fare == null ? null : fare.overtimeAmount(),
                fare == null ? null : fare.finalAmount());
    }
}

package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Instant;

/** An ended trip as the user sees it in the history (US8.5). */
public record PastTrip(
        String id,
        String vehicleCode,
        String startHubCode,
        String endHubCode,
        Instant startedAt,
        Instant endedAt,
        int billedMinutes,
        BigDecimal overtimeAmount,
        BigDecimal finalAmount) {
}

package pt.ua.tqs.penedomove.zone;

import java.time.Instant;

public record NewZoneAlert(
        String tripId,
        String vehicleCode,
        String accountId,
        String zoneId,
        double lat,
        double lon,
        Instant readingAt,
        Instant raisedAt) {
}

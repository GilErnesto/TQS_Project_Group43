package pt.ua.tqs.penedomove.zone;

import java.time.Instant;

public record ZoneAlertView(
        String id,
        String vehicleCode,
        String userName,
        String userEmail,
        String zoneName,
        Position position,
        Instant readingAt,
        Instant raisedAt,
        ZoneAlertStatus status,
        Instant closedAt,
        CloseReason closeReason,
        String closedBy) {
}

package pt.ua.tqs.penedomove.alert;

import java.time.Instant;

public record FaultAlert(
        String id,
        String vehicleId,
        String hubId,
        String faultCode,
        Instant readingAt,
        AlertStatus status,
        String ticketId) {
}

package pt.ua.tqs.penedomove.telemetry;

import java.time.Instant;

public record TelemetryReading(
        String vehicleId,
        Instant timestamp,
        int batteryPercent,
        double lat,
        double lon,
        String hubId,
        boolean locked,
        String faultCode) {
}

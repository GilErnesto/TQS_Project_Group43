package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record FleetRow(
        String code,
        VehicleType type,
        String model,
        VehicleState state,
        int batteryPercent,
        String hubCode,
        String clientId,
        String clientName,
        Instant lastReadingAt) {
}

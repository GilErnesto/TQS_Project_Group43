package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record RegisteredVehicle(
        String code,
        VehicleType type,
        String model,
        String clientId,
        String hubCode,
        VehicleState state,
        int batteryPercent,
        Instant lastReadingAt) {
}

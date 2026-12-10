package pt.ua.tqs.penedomove.vehicle;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import pt.ua.tqs.penedomove.hub.Location;

public record FleetVehicle(
        String code,
        VehicleType type,
        String model,
        VehicleState state,
        int batteryPercent,
        String hubCode,
        String clientId,
        String clientName,
        Instant lastReadingAt,
        boolean telemetryOverdue,
        @Schema(nullable= true) Location position) {
}

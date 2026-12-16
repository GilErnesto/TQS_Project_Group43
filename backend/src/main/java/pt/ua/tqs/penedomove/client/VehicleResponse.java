package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.vehicle.FleetRow;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

record VehicleResponse(
        String id, VehicleType type, VehicleState state, int batteryPercent, String hubCode, Instant lastReadingAt,
        @Schema(nullable= true) Location position) {

    static VehicleResponse of(FleetRow vehicle) {
        return new VehicleResponse(vehicle.code(), vehicle.type(), vehicle.state(), vehicle.batteryPercent(),
                vehicle.hubCode(), vehicle.lastReadingAt(), vehicle.position());
    }

    static VehicleResponse of(RegisteredVehicle vehicle, Location position) {
        return new VehicleResponse(vehicle.code(), vehicle.type(), vehicle.state(), vehicle.batteryPercent(),
                vehicle.hubCode(), vehicle.lastReadingAt(), position);
    }
}

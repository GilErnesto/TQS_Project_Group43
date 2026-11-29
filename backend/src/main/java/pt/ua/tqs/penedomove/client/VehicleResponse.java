package pt.ua.tqs.penedomove.client;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleState;

record VehicleResponse(String id, VehicleState state, int batteryPercent, Instant lastReadingAt) {

    static VehicleResponse of(Vehicle vehicle) {
        return new VehicleResponse(vehicle.id(), vehicle.state(), vehicle.batteryPercent(), vehicle.lastReadingAt());
    }
}

package pt.ua.tqs.penedomove.kpi;

import pt.ua.tqs.penedomove.vehicle.VehicleType;

public record VehicleTypeKpi(VehicleType vehicleType, long trips, long minutesInUse, double utilizationRate) {
}

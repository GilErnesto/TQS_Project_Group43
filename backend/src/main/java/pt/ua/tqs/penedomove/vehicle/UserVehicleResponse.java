package pt.ua.tqs.penedomove.vehicle;

record UserVehicleResponse(String id, VehicleState state, int batteryPercent, boolean residentOnly) {

    static UserVehicleResponse of(Vehicle vehicle) {
        return new UserVehicleResponse(vehicle.id(), vehicle.state(), vehicle.batteryPercent(), vehicle.residentOnly());
    }
}

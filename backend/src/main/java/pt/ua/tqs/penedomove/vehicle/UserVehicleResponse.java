package pt.ua.tqs.penedomove.vehicle;

record UserVehicleResponse(String id, VehicleType type, VehicleState state, int batteryPercent) {

    static UserVehicleResponse of(Vehicle vehicle) {
        return new UserVehicleResponse(vehicle.id(), vehicle.type(), vehicle.state(), vehicle.batteryPercent());
    }
}

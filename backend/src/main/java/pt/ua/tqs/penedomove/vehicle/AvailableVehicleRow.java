package pt.ua.tqs.penedomove.vehicle;

record AvailableVehicleRow(
        String hubCode,
        String hubName,
        Long distanceMetres,
        String vehicleCode,
        VehicleType type,
        int batteryPercent,
        String clientId) {
}

package pt.ua.tqs.penedomove.vehicle;

import java.util.List;

public record HubAvailability(String hubCode, String hubName, Long distanceMetres, List<AvailableVehicle> vehicles) {

    static HubAvailability of(List<AvailableVehicleRow> rowsOfOneHub) {
        var hub= rowsOfOneHub.getFirst();
        var vehicles= rowsOfOneHub.stream()
                .map(row -> new AvailableVehicle(row.vehicleCode(), row.type(), row.batteryPercent()))
                .toList();
        return new HubAvailability(hub.hubCode(), hub.hubName(), hub.distanceMetres(), vehicles);
    }
}

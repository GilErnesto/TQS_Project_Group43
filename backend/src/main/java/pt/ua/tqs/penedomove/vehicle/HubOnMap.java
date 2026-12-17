package pt.ua.tqs.penedomove.vehicle;

import java.util.Map;

public record HubOnMap(String code, String clientId, String name, double lat, double lon, Map<VehicleType, Integer> available) {
}

package pt.ua.tqs.penedomove.vehicle;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.hub.HubRepository;

@Service
class HubMapService {

    private final VehicleSearchService vehicleSearch;
    private final HubRepository hubs;

    HubMapService(VehicleSearchService vehicleSearch, HubRepository hubs) {
        this.vehicleSearch= vehicleSearch;
        this.hubs= hubs;
    }

    List<HubOnMap> map(String userEmail, String clientId) {
        var availableByHub= vehicleSearch.search(userEmail, VehicleSearch.of(null, null, null, null)).stream()
                .collect(Collectors.toMap(HubAvailability::hubCode, HubMapService::countByType));
        return hubs.findAll(clientId).stream()
                .map(hub -> new HubOnMap(
                        hub.code(),
                        hub.clientId(),
                        hub.name(),
                        hub.location().lat(),
                        hub.location().lon(),
                        availableByHub.getOrDefault(hub.code(), countByType(List.of()))))
                .toList();
    }

    private static Map<VehicleType, Integer> countByType(HubAvailability hub) {
        return countByType(hub.vehicles());
    }

    private static Map<VehicleType, Integer> countByType(List<AvailableVehicle> vehicles) {
        var counts= new EnumMap<VehicleType, Integer>(VehicleType.class);
        for (var type : VehicleType.values()) {
            counts.put(type, 0);
        }
        vehicles.forEach(vehicle -> counts.merge(vehicle.type(), 1, Integer::sum));
        return counts;
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class InMemoryVehicleRepository implements VehicleRepository {

    private final Map<String, Vehicle> vehicles= new ConcurrentHashMap<>();

    InMemoryVehicleRepository(@Value("${penedomove.vehicles.seed-count:0}") int seedCount) {
        for (int index= 1; index <= seedCount; index++) {
            var id= "EB-%03d".formatted(index);
            vehicles.put(id, new Vehicle(id, VehicleState.AVAILABLE, 100, null));
        }
    }

    @Override
    public Optional<Vehicle> findById(String id) {
        return Optional.ofNullable(vehicles.get(id));
    }

    @Override
    public void save(Vehicle vehicle) {
        vehicles.put(vehicle.id(), vehicle);
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository {

    Optional<Vehicle> findById(String id);

    List<Vehicle> findByClientId(String clientId);

    void save(Vehicle vehicle);
}

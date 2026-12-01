package pt.ua.tqs.penedomove.vehicle;

import java.util.Optional;

public interface VehicleRepository {

    Optional<Vehicle> findById(String id);

    void save(Vehicle vehicle);
}

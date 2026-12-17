package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VehicleRepository {

    Optional<Vehicle> findById(String id);

    List<Vehicle> findByClientId(String clientId);

    void save(Vehicle vehicle);

    void recordPosition(String vehicleId, double lat, double lon);

    Optional<String> currentHubCode(String vehicleId);

    Optional<String> claimHub(String vehicleId, String hubCode);

    void assignHub(String vehicleId, String hubCode);

    void recordTelemetryStateChange(String vehicleId, VehicleState from, VehicleState to, String hubCode, Instant at);
}

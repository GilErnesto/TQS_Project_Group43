package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaVehicleRepository implements VehicleRepository {

    private final VehicleJpaRepository vehicles;

    JpaVehicleRepository(VehicleJpaRepository vehicles) {
        this.vehicles= vehicles;
    }

    @Override
    public Optional<Vehicle> findById(String id) {
        return vehicles.findByCode(id).map(VehicleEntity::toDomain);
    }

    @Override
    public List<Vehicle> findByClientId(String clientId) {
        return Uuids.parse(clientId)
                .map(uuid -> vehicles.findByClientIdOrderByCode(uuid).stream().map(VehicleEntity::toDomain).toList())
                .orElse(List.of());
    }

    @Override
    @Transactional
    public void save(Vehicle vehicle) {
        var entity= vehicles.findByCode(vehicle.id()).orElse(null);
        if (entity == null) {
            vehicles.saveAndFlush(VehicleEntity.create(vehicle));
        } else {
            entity.update(vehicle);
            vehicles.saveAndFlush(entity);
        }
    }

    @Override
    @Transactional
    public void recordPosition(String vehicleId, double lat, double lon) {
        vehicles.recordPosition(vehicleId, lat, lon);
    }

    @Override
    public Optional<String> currentHubCode(String vehicleId) {
        return vehicles.currentHubCode(vehicleId);
    }

    @Override
    @Transactional
    public Optional<String> claimHub(String vehicleId, String hubCode) {
        return vehicles.claimHub(vehicleId, hubCode);
    }

    @Override
    @Transactional
    public void assignHub(String vehicleId, String hubCode) {
        vehicles.assignHub(vehicleId, hubCode);
    }

    @Override
    @Transactional
    public void recordTelemetryStateChange(String vehicleId, VehicleState from, VehicleState to, String hubCode, Instant at) {
        vehicles.recordTelemetryStateChange(vehicleId, from.name(), to.name(), hubCode, at);
    }
}

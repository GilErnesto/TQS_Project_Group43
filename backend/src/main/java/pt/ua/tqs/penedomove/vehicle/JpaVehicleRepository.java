package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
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
}

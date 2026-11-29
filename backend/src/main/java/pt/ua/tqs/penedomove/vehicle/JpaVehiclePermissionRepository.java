package pt.ua.tqs.penedomove.vehicle;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
class JpaVehiclePermissionRepository implements VehiclePermissionRepository {

    private final VehicleJpaRepository vehicles;

    JpaVehiclePermissionRepository(VehicleJpaRepository vehicles) {
        this.vehicles= vehicles;
    }

    @Override
    public Set<VehicleType> permittedTypes(String clientId, UserProfile profile) {
        return Uuids.parse(clientId)
                .map(uuid -> vehicles.permittedTypes(uuid, profile.name()).stream()
                        .map(VehicleType::valueOf)
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
    }
}

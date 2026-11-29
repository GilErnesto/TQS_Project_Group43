package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface VehicleJpaRepository extends JpaRepository<VehicleEntity, UUID> {

    Optional<VehicleEntity> findByCode(String code);

    List<VehicleEntity> findByClientIdOrderByCode(UUID clientId);

    @Query(nativeQuery= true, value= """
            SELECT p.vehicle_type FROM vehicle_permission p
            JOIN rule_set r ON r.id = p.rule_set_id
            WHERE r.client_id = :clientId AND r.valid_to IS NULL AND p.user_profile = :profile""")
    List<String> permittedTypes(UUID clientId, String profile);
}

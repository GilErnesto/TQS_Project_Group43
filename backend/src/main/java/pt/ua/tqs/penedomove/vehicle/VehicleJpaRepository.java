package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface VehicleJpaRepository extends JpaRepository<VehicleEntity, UUID> {

    Optional<VehicleEntity> findByCode(String code);

    List<VehicleEntity> findByClientIdOrderByCode(UUID clientId);

    @Query(nativeQuery= true, value= """
            SELECT p.vehicle_type FROM vehicle_permission p
            JOIN rule_set r ON r.id = p.rule_set_id
            WHERE r.client_id = :clientId AND r.valid_to IS NULL AND p.user_profile = :profile""")
    List<String> permittedTypes(UUID clientId, String profile);

    @Modifying
    @Query(nativeQuery= true, value= """
            UPDATE vehicle
            SET last_position = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)
            WHERE code = :code""")
    int recordPosition(String code, double lat, double lon);

    @Query(nativeQuery= true, value= """
            SELECT h.code FROM vehicle v JOIN hub h ON h.id = v.hub_id
            WHERE v.code = :code""")
    Optional<String> currentHubCode(String code);

    @Query(nativeQuery= true, value= """
            SELECT h.code FROM hub h JOIN vehicle v ON v.code = :code
            WHERE upper(h.code) = upper(:hubCode) AND h.removed_at IS NULL AND h.client_id = v.client_id
              AND (SELECT count(*) FROM vehicle o WHERE o.hub_id = h.id AND o.state <> 'RETIRED' AND o.id <> v.id) < h.capacity
            FOR UPDATE OF h""")
    Optional<String> claimHub(String code, String hubCode);

    @Modifying
    @Query(nativeQuery= true, value= """
            UPDATE vehicle SET hub_id = (SELECT id FROM hub WHERE code = :hubCode)
            WHERE code = :code""")
    int assignHub(String code, String hubCode);

    @Modifying
    @Query(nativeQuery= true, value= """
            INSERT INTO vehicle_state_change (vehicle_id, from_state, to_state, hub_id, cause, changed_at)
            SELECT v.id, :fromState, :toState, (SELECT id FROM hub WHERE code = :hubCode), 'TELEMETRY', :at
            FROM vehicle v WHERE v.code = :code""")
    int recordTelemetryStateChange(String code, String fromState, String toState, String hubCode, Instant at);
}

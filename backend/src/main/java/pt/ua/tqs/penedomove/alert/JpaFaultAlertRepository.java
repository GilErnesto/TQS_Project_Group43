package pt.ua.tqs.penedomove.alert;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaFaultAlertRepository implements FaultAlertRepository {

    private final FaultAlertJpaRepository alerts;
    private final EntityManager entityManager;

    JpaFaultAlertRepository(FaultAlertJpaRepository alerts, EntityManager entityManager) {
        this.alerts= alerts;
        this.entityManager= entityManager;
    }

    @Override
    public Optional<FaultAlert> findById(String id) {
        return Uuids.parse(id).flatMap(alerts::findById).map(entity -> toDomain(List.of(entity)).get(0));
    }

    @Override
    public List<FaultAlert> findByStatus(AlertStatus status) {
        return toDomain(alerts.findByStatus(status));
    }

    @Override
    public List<FaultAlert> findOpenByVehicle(String vehicleId) {
        return findByStatus(AlertStatus.OPEN).stream().filter(alert -> alert.vehicleId().equals(vehicleId)).toList();
    }

    @Override
    @Transactional
    public void add(FaultAlert alert) {
        entityManager.persist(toEntity(alert));
        entityManager.flush();
    }

    @Override
    @Transactional
    public void replace(FaultAlert alert) {
        alerts.saveAndFlush(toEntity(alert));
    }

    private FaultAlertEntity toEntity(FaultAlert alert) {
        var vehicleId= alerts.vehicleIdByCode(alert.vehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown vehicle: " + alert.vehicleId()));
        var hubId= alert.hubId() == null ? null : alerts.hubIdByCode(alert.hubId()).orElse(null);
        return new FaultAlertEntity(alert, vehicleId, hubId);
    }

    private List<FaultAlert> toDomain(List<FaultAlertEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        var vehicleCodes= codes(alerts.vehicleCodes(entities.stream().map(FaultAlertEntity::vehicleId).collect(Collectors.toSet())));
        var hubIds= entities.stream().map(FaultAlertEntity::hubId).filter(Objects::nonNull).collect(Collectors.toSet());
        var hubCodes= hubIds.isEmpty() ? Map.<String, String>of() : codes(alerts.hubCodes(hubIds));
        return entities.stream()
                .map(entity -> entity.toDomain(
                        vehicleCodes.get(entity.vehicleId().toString()),
                        entity.hubId() == null ? null : hubCodes.get(entity.hubId().toString())))
                .toList();
    }

    private static Map<String, String> codes(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(row -> (String) row[0], row -> (String) row[1]));
    }
}

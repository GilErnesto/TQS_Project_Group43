package pt.ua.tqs.penedomove.alert;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
class JpaFaultAlertRepository implements FaultAlertRepository {

    private final FaultAlertJpaRepository alerts;

    JpaFaultAlertRepository(FaultAlertJpaRepository alerts) {
        this.alerts= alerts;
    }

    @Override
    public Optional<FaultAlert> findById(String id) {
        return Uuids.parse(id).flatMap(alerts::findById).map(this::toDomain);
    }

    @Override
    public List<FaultAlert> findByStatus(AlertStatus status) {
        return alerts.findByStatus(status).stream().map(this::toDomain).toList();
    }

    @Override
    public void save(FaultAlert alert) {
        var vehicleId= alerts.vehicleIdByCode(alert.vehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown vehicle: " + alert.vehicleId()));
        var hubId= alert.hubId() == null ? null : alerts.hubIdByCode(alert.hubId()).orElse(null);
        alerts.saveAndFlush(new FaultAlertEntity(alert, vehicleId, hubId));
    }

    private FaultAlert toDomain(FaultAlertEntity entity) {
        var hubCode= entity.hubId() == null ? null : alerts.hubCodeById(entity.hubId());
        return entity.toDomain(alerts.vehicleCodeById(entity.vehicleId()), hubCode);
    }
}

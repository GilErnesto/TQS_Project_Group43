package pt.ua.tqs.penedomove.alert;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
class InMemoryFaultAlertRepository implements FaultAlertRepository {

    private final Map<String, FaultAlert> alerts= new ConcurrentHashMap<>();

    @Override
    public Optional<FaultAlert> findById(String id) {
        return Optional.ofNullable(alerts.get(id));
    }

    @Override
    public List<FaultAlert> findByStatus(AlertStatus status) {
        return alerts.values().stream().filter(alert -> alert.status() == status).toList();
    }

    @Override
    public void save(FaultAlert alert) {
        alerts.put(alert.id(), alert);
    }
}

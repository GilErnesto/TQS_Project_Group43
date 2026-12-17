package pt.ua.tqs.penedomove.alert;

import java.util.List;
import java.util.Optional;

interface FaultAlertRepository {

    Optional<FaultAlert> findById(String id);

    List<FaultAlert> findByStatus(AlertStatus status);

    List<FaultAlert> findOpenByVehicle(String vehicleId);

    void add(FaultAlert alert);

    void replace(FaultAlert alert);
}

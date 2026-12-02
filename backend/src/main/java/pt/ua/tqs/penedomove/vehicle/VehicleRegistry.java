package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Optional;

public interface VehicleRegistry {

    boolean codeTaken(String code);

    Optional<HubSlot> lockHub(String hubCode);

    void register(RegisteredVehicle vehicle);

    Optional<RegisteredVehicle> find(String code);

    List<FleetRow> fleet(FleetFilter filter);

    record HubSlot(String hubCode, String clientId, int capacity, long vehicles) {
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import pt.ua.tqs.penedomove.hub.Location;

public interface VehicleRegistry {

    boolean codeTaken(String code);

    Optional<HubSlot> lockHub(String hubCode);

    void register(RegisteredVehicle vehicle);

    Optional<RegisteredVehicle> find(String code);

    List<FleetRow> fleet(FleetFilter filter);

    Optional<Location> lastPosition(String code);

    Optional<RegisteredVehicle> lock(String code);

    void changeState(String code, VehicleState state, Instant at);

    void moveTo(String code, String hubCode, String clientId);

    /** The vehicle left its hub for a trip: it no longer takes a space there. */
    void leaveHub(String code);

    void recordManualChange(String code, VehicleState from, VehicleState to, String hubCode, String changedBy, Instant at);

    void recordChange(
            String code, VehicleState from, VehicleState to, String hubCode, String changedBy, StateChangeCause cause,
            Instant at);

    List<VehicleHistoryEntry> history(String code);

    record HubSlot(String hubCode, String clientId, int capacity, long vehicles) {
    }
}

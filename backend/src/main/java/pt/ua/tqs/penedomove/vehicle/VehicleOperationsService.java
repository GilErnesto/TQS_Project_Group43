package pt.ua.tqs.penedomove.vehicle;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class VehicleOperationsService {

    private static final Set<VehicleState> NOT_MOVABLE= Set.of(VehicleState.RESERVED, VehicleState.IN_USE, VehicleState.RETIRED);
    private static final Set<VehicleState> CLEARS_TICKETS= Set.of(VehicleState.AVAILABLE, VehicleState.RETIRED);
    private static final String CLOSED_BY_ADMIN= "Fechado pelo administrador";

    private final VehicleRegistry registry;
    private final OpenTickets openTickets;
    private final Clock clock;
    private final int minimumBattery;

    VehicleOperationsService(
            VehicleRegistry registry,
            OpenTickets openTickets,
            Clock clock,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.registry= registry;
        this.openTickets= openTickets;
        this.clock= clock;
        this.minimumBattery= minimumBattery;
    }

    @Transactional
    RegisteredVehicle changeState(String adminEmail, String code, VehicleState target) {
        return changeLocked(adminEmail, code, target);
    }

    @Transactional
    RegisteredVehicle retire(String adminEmail, String code) {
        return changeLocked(adminEmail, code, VehicleState.RETIRED);
    }

    /** Must run inside a transaction, so that the vehicle stays locked until the change is recorded. */
    private RegisteredVehicle changeLocked(String adminEmail, String code, VehicleState target) {
        var vehicle= locked(code);
        var next= VehicleLifecycle.manualChange(vehicle.state(), target, vehicle.batteryPercent(), minimumBattery);
        var now= clock.instant();
        if (CLEARS_TICKETS.contains(target) && openTickets.hasOpenTicket(vehicle.code())) {
            openTickets.closeOpenTicket(vehicle.code(), CLOSED_BY_ADMIN, now);
        }
        registry.changeState(vehicle.code(), next, now);
        registry.recordManualChange(vehicle.code(), vehicle.state(), next, vehicle.hubCode(), adminEmail, now);
        return current(vehicle.code());
    }

    @Transactional
    RegisteredVehicle move(String adminEmail, String code, String hubCode) {
        var vehicle= locked(code);
        if (NOT_MOVABLE.contains(vehicle.state())) {
            throw new VehicleNotMovableException("A %s vehicle cannot be moved".formatted(vehicle.state()));
        }
        var hub= registry.lockHub(normalised(hubCode)).orElseThrow(() -> new InvalidVehicleException("Unknown hub"));
        if (hub.hubCode().equals(vehicle.hubCode())) {
            throw new VehicleNotMovableException("The vehicle is already at this hub");
        }
        if (!hub.clientId().equals(vehicle.clientId())) {
            throw new VehicleNotMovableException("A vehicle can only be moved to a hub of its own client");
        }
        if (hub.vehicles() >= hub.capacity()) {
            throw new HubFullException();
        }
        registry.moveTo(vehicle.code(), hub.hubCode(), hub.clientId());
        registry.recordManualChange(
                vehicle.code(), vehicle.state(), vehicle.state(), hub.hubCode(), adminEmail, clock.instant());
        return current(vehicle.code());
    }

    List<VehicleHistoryEntry> history(String code) {
        return registry.history(current(normalised(code)).code());
    }

    private RegisteredVehicle locked(String code) {
        return registry.lock(normalised(code)).orElseThrow(VehicleNotFoundException::new);
    }

    private RegisteredVehicle current(String code) {
        return registry.find(code).orElseThrow(VehicleNotFoundException::new);
    }

    private static String normalised(String code) {
        return code.toUpperCase(Locale.ROOT);
    }
}

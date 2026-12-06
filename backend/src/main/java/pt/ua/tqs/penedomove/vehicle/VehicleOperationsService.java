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
        var vehicle= locked(code);
        var next= VehicleLifecycle.manualChange(vehicle.state(), target, vehicle.batteryPercent(), minimumBattery);
        if (vehicle.state() == VehicleState.MAINTENANCE && openTickets.hasOpenTicket(vehicle.code())) {
            throw new VehicleUnderRepairException();
        }
        var now= clock.instant();
        registry.changeState(vehicle.code(), next, now);
        registry.recordManualChange(vehicle.code(), vehicle.state(), next, vehicle.hubCode(), adminEmail, now);
        return current(vehicle.code());
    }

    @Transactional
    RegisteredVehicle retire(String adminEmail, String code) {
        return changeState(adminEmail, code, VehicleState.RETIRED);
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

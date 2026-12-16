package pt.ua.tqs.penedomove.vehicle;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class FleetService {

    private final VehicleRegistry registry;
    private final Clock clock;
    private final Duration staleAfter;

    FleetService(VehicleRegistry registry, Clock clock, @Value("${penedomove.fleet.stale-after}") Duration staleAfter) {
        this.registry= registry;
        this.clock= clock;
        this.staleAfter= staleAfter;
    }

    List<FleetVehicle> fleet(FleetFilter filter) {
        var overdueBefore= clock.instant().minus(staleAfter);
        return registry.fleet(filter).stream()
                .map(row -> new FleetVehicle(row.code(), row.type(), row.model(), row.state(), row.batteryPercent(),
                        row.hubCode(), row.clientId(), row.clientName(), row.lastReadingAt(), overdue(row, overdueBefore),
                        row.position()))
                .toList();
    }

    private static boolean overdue(FleetRow row, Instant overdueBefore) {
        if (row.state() == VehicleState.RETIRED) {
            return false;
        }
        return row.lastReadingAt() == null || row.lastReadingAt().isBefore(overdueBefore);
    }
}

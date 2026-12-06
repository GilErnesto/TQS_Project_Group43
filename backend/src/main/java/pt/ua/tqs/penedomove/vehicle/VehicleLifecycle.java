package pt.ua.tqs.penedomove.vehicle;

import java.util.Map;
import java.util.Set;

final class VehicleLifecycle {

    private static final Map<VehicleState, Set<VehicleState>> MANUAL_CHANGES= Map.of(
            VehicleState.AVAILABLE, Set.of(VehicleState.MAINTENANCE, VehicleState.RETIRED),
            VehicleState.UNAVAILABLE, Set.of(VehicleState.MAINTENANCE, VehicleState.RETIRED),
            VehicleState.MAINTENANCE, Set.of(VehicleState.AVAILABLE, VehicleState.RETIRED));

    private VehicleLifecycle() {
    }

    static VehicleState manualChange(VehicleState from, VehicleState to, int batteryPercent, int minimumBattery) {
        if (!MANUAL_CHANGES.getOrDefault(from, Set.of()).contains(to)) {
            throw new TransitionNotAllowedException(from, to);
        }
        if (to == VehicleState.AVAILABLE && batteryPercent < minimumBattery) {
            return VehicleState.UNAVAILABLE;
        }
        return to;
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * What bookings and trips (Epic 8) may do to a vehicle. The caller locks the vehicle and decides whether the booking
 * or trip is allowed; this class only says whether the vehicle itself can be used, applies the change and records it.
 */
@Service
public class VehicleUse {

    private final VehicleRegistry registry;
    private final VehiclePermissionRepository permissions;
    private final int minimumBattery;

    VehicleUse(
            VehicleRegistry registry,
            VehiclePermissionRepository permissions,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.registry= registry;
        this.permissions= permissions;
        this.minimumBattery= minimumBattery;
    }

    /** Locks the vehicle row until the end of the caller's transaction. */
    public Optional<RegisteredVehicle> lock(String code) {
        return registry.lock(code.toUpperCase(Locale.ROOT));
    }

    /** Below this battery level a vehicle cannot be booked. */
    public int minimumBattery() {
        return minimumBattery;
    }

    /** Whether the client lets users of the given profile use vehicles of this type. */
    public boolean permitted(RegisteredVehicle vehicle, UserProfile profile) {
        return permissions.permittedTypes(vehicle.clientId(), profile).contains(vehicle.type());
    }

    /** An available vehicle becomes reserved for a booking. */
    public void reserve(RegisteredVehicle vehicle, String bookedBy, Instant at) {
        if (vehicle.state() != VehicleState.AVAILABLE) {
            throw new IllegalStateException("A %s vehicle cannot be reserved".formatted(vehicle.state()));
        }
        change(vehicle, VehicleState.RESERVED, bookedBy, StateChangeCause.BOOKING, at);
    }

    /**
     * A reserved vehicle whose booking ended without a trip is offered again, or becomes unavailable if its battery
     * is now below the minimum. A vehicle that is no longer reserved (for example, in maintenance) is left as it is.
     */
    public void release(RegisteredVehicle vehicle, Instant at) {
        if (vehicle.state() != VehicleState.RESERVED) {
            return;
        }
        var next= vehicle.batteryPercent() < minimumBattery ? VehicleState.UNAVAILABLE : VehicleState.AVAILABLE;
        change(vehicle, next, null, StateChangeCause.BOOKING, at);
    }

    private void change(RegisteredVehicle vehicle, VehicleState to, String changedBy, StateChangeCause cause, Instant at) {
        registry.changeState(vehicle.code(), to, at);
        registry.recordChange(vehicle.code(), vehicle.state(), to, vehicle.hubCode(), changedBy, cause, at);
    }
}

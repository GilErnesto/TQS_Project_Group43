package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * What the maintenance tickets may do to a vehicle: lock it while a ticket is opened and put it in maintenance. The
 * caller decides whether a ticket may be opened; this class only applies the change and records it.
 */
@Service
public class VehicleMaintenance {

    private final VehicleRegistry registry;
    private final ApplicationEventPublisher events;
    private final int minimumBattery;

    VehicleMaintenance(
            VehicleRegistry registry,
            ApplicationEventPublisher events,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.registry= registry;
        this.events= events;
        this.minimumBattery= minimumBattery;
    }

    /** Locks the vehicle row until the end of the caller's transaction. */
    public Optional<RegisteredVehicle> lock(String code) {
        return registry.lock(code.toUpperCase(Locale.ROOT));
    }

    /**
     * Like {@link #putInMaintenance}, but also for a vehicle in a trip, as when telemetry reports a fault during one:
     * the trip goes on, and ending it leaves the vehicle in maintenance.
     */
    public void putInMaintenanceDuringTrip(RegisteredVehicle vehicle, String changedBy, Instant at) {
        if (vehicle.state() != VehicleState.IN_USE) {
            putInMaintenance(vehicle, changedBy, at);
            return;
        }
        registry.changeState(vehicle.code(), VehicleState.MAINTENANCE, at);
        registry.recordChange(
                vehicle.code(), VehicleState.IN_USE, VehicleState.MAINTENANCE, vehicle.hubCode(), changedBy,
                StateChangeCause.TICKET, at);
    }

    /**
     * Puts the vehicle in maintenance, recording the ticket as the cause. A vehicle already in maintenance is left as
     * it is. A reserved vehicle loses its reservation's guarantee, as when telemetry reports a fault.
     */
    public void putInMaintenance(RegisteredVehicle vehicle, String changedBy, Instant at) {
        var from= vehicle.state();
        if (from == VehicleState.IN_USE || from == VehicleState.RETIRED) {
            throw new IllegalStateException("A %s vehicle cannot be put in maintenance by a ticket".formatted(from));
        }
        if (from == VehicleState.MAINTENANCE) {
            return;
        }
        registry.changeState(vehicle.code(), VehicleState.MAINTENANCE, at);
        registry.recordChange(
                vehicle.code(), from, VehicleState.MAINTENANCE, vehicle.hubCode(), changedBy, StateChangeCause.TICKET, at);
        if (from == VehicleState.RESERVED) {
            // future US (Epic 8): reservation fallback, as for a fault reported by telemetry
            events.publishEvent(new ReservationAtRisk(vehicle.code()));
        }
    }

    public VehicleState returnToService(RegisteredVehicle vehicle, String changedBy, Instant at) {
        var from= vehicle.state();
        if (from != VehicleState.MAINTENANCE) {
            return from;
        }
        var next= vehicle.batteryPercent() < minimumBattery ? VehicleState.UNAVAILABLE : VehicleState.AVAILABLE;
        registry.changeState(vehicle.code(), next, at);
        registry.recordChange(vehicle.code(), from, next, vehicle.hubCode(), changedBy, StateChangeCause.TICKET, at);
        return next;
    }
}

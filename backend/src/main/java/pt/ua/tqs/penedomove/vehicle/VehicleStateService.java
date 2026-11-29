package pt.ua.tqs.penedomove.vehicle;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;

@Service
class VehicleStateService implements TelemetryHandler {

    private static final Logger LOG= LoggerFactory.getLogger(VehicleStateService.class);

    private final VehicleRepository repository;
    private final ApplicationEventPublisher events;
    private final int minimumBattery;

    VehicleStateService(
            VehicleRepository repository,
            ApplicationEventPublisher events,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.repository= repository;
        this.events= events;
        this.minimumBattery= minimumBattery;
    }

    @Override
    public void handle(TelemetryReading reading) {
        var known= repository.findById(reading.vehicleId());
        if (known.isEmpty()) {
            LOG.warn("Rejected telemetry from unknown vehicle {}", reading.vehicleId());
            return;
        }
        var vehicle= known.get();
        var next= nextState(vehicle.state(), reading);
        repository.save(new Vehicle(vehicle.id(), next, reading.batteryPercent(), reading.timestamp(), vehicle.clientId(), vehicle.residentOnly()));
        if (next != vehicle.state()) {
            raiseEvents(vehicle.state(), next, reading);
        }
    }

    private VehicleState nextState(VehicleState current, TelemetryReading reading) {
        if (current == VehicleState.RETIRED || current == VehicleState.MAINTENANCE) {
            return current;
        }
        if (reading.faultCode() != null) {
            return VehicleState.MAINTENANCE;
        }
        var lowBattery= reading.batteryPercent() < minimumBattery;
        return switch (current) {
            case AVAILABLE, RESERVED -> lowBattery ? VehicleState.UNAVAILABLE : current;
            case UNAVAILABLE -> lowBattery ? current : VehicleState.AVAILABLE;
            default -> current;
        };
    }

    private void raiseEvents(VehicleState previous, VehicleState next, TelemetryReading reading) {
        if (next == VehicleState.MAINTENANCE) {
            events.publishEvent(new VehicleFaulted(
                    reading.vehicleId(), reading.hubId(), reading.faultCode(), reading.timestamp()));
        }
        if (previous == VehicleState.RESERVED) {
            // future US: reservation fallback
            events.publishEvent(new ReservationAtRisk(reading.vehicleId()));
        } else if (previous == VehicleState.IN_USE) {
            // future US: stop the trip
            events.publishEvent(new ActiveTripFaulted(reading.vehicleId(), reading.faultCode()));
        }
    }
}

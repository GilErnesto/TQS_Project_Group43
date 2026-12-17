package pt.ua.tqs.penedomove.maintenance;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.alert.FaultAlert;
import pt.ua.tqs.penedomove.alert.TicketOpener;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleMaintenance;
import pt.ua.tqs.penedomove.vehicle.VehicleState;

/**
 * Opens maintenance tickets, by hand or from a fault alert. The vehicle row is locked first, so two tickets for the
 * same vehicle, or a ticket and a manual state change, are never decided at the same time.
 */
@Service
class MaintenanceTicketService implements TicketOpener {

    static final int MAX_FAULT_CODE_LENGTH= 64;

    private final TicketRepository tickets;
    private final VehicleMaintenance vehicles;
    private final SlaPolicy sla;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    MaintenanceTicketService(
            TicketRepository tickets, VehicleMaintenance vehicles, SlaPolicy sla, Clock clock,
            ApplicationEventPublisher events) {
        this.tickets= tickets;
        this.vehicles= vehicles;
        this.sla= sla;
        this.clock= clock;
        this.events= events;
    }

    @Transactional
    MaintenanceTicket open(String technician, OpenTicketRequest request) {
        var code= required(request.vehicleCode(), "The vehicle code is required.").toUpperCase(Locale.ROOT);
        var faultCode= faultCode(request.faultCode());
        var severity= severity(request.severity());
        var vehicle= vehicles.lock(code).orElseThrow(() -> new TicketNotFoundException("Vehicle not found"));
        return openFor(vehicle, vehicle.hubCode(), faultCode, severity, technician, false);
    }

    /** A rider reports the fault during the trip: unlike {@link #open}, a vehicle in use is accepted. */
    @Transactional
    MaintenanceTicket openDuringTrip(String rider, OpenTicketRequest request) {
        var code= required(request.vehicleCode(), "The vehicle code is required.").toUpperCase(Locale.ROOT);
        var faultCode= faultCode(request.faultCode());
        var severity= severity(request.severity());
        var vehicle= vehicles.lock(code).orElseThrow(() -> new TicketNotFoundException("Vehicle not found"));
        return openFor(vehicle, vehicle.hubCode(), faultCode, severity, rider, true);
    }

    @Override
    @Transactional
    public String open(FaultAlert alert, Severity severity, String openedBy) {
        severity(severity);
        var vehicle= vehicles.lock(alert.vehicleId()).orElseThrow(() -> new TicketNotFoundException("Vehicle not found"));
        return openFor(vehicle, alert.hubId(), alert.faultCode(), severity, openedBy, false).id();
    }

    MaintenanceTicket find(String id) {
        return tickets.find(id).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
    }

    private MaintenanceTicket openFor(
            RegisteredVehicle vehicle, String hubCode, String faultCode, Severity severity, String technician,
            boolean duringTrip) {
        if (vehicle.state() == VehicleState.RETIRED) {
            throw new TicketConflictException("A retired vehicle cannot have a maintenance ticket.");
        }
        if (vehicle.state() == VehicleState.IN_USE && !duringTrip) {
            throw new TicketConflictException("The vehicle is in use; open the ticket after the trip ends.");
        }
        tickets.openTicketOf(vehicle.code()).ifPresent(open -> {
            throw new TicketConflictException("The vehicle already has an open ticket: " + open);
        });
        // Postgres keeps microseconds: the answer must show the instant that is stored.
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var ticket= new MaintenanceTicket(
                UUID.randomUUID().toString(), vehicle.code(), hubCode, faultCode, severity, TicketStatus.OPEN, now,
                sla.deadline(severity, now));
        if (duringTrip) {
            vehicles.putInMaintenanceDuringTrip(vehicle, technician, now);
        } else {
            vehicles.putInMaintenance(vehicle, technician, now);
        }
        tickets.add(ticket, technician);
        events.publishEvent(new TicketOpened(vehicle.code(), ticket.id()));
        return ticket;
    }

    private static String faultCode(String value) {
        var faultCode= required(value, "The type of fault is required.");
        if (faultCode.length() > MAX_FAULT_CODE_LENGTH) {
            throw new InvalidTicketException("The type of fault has at most %d characters.".formatted(MAX_FAULT_CODE_LENGTH));
        }
        return faultCode;
    }

    private static Severity severity(Severity severity) {
        if (severity == null) {
            throw new InvalidTicketException("The severity is required.");
        }
        return severity;
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidTicketException(message);
        }
        return value.strip();
    }
}

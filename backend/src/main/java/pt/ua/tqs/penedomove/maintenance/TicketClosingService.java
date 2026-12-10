package pt.ua.tqs.penedomove.maintenance;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.vehicle.VehicleMaintenance;

@Service
class TicketClosingService {

    private final TicketRepository tickets;
    private final Technicians technicians;
    private final VehicleMaintenance vehicles;
    private final RiderTrips trips;
    private final Clock clock;

    TicketClosingService(TicketRepository tickets, Technicians technicians, VehicleMaintenance vehicles,
            RiderTrips trips, Clock clock) {
        this.tickets= tickets;
        this.technicians= technicians;
        this.vehicles= vehicles;
        this.trips= trips;
        this.clock= clock;
    }

    @Transactional
    ClosedTicket close(String ticketId, String technicianEmail, CloseTicketRequest request) {
        var repairNotes= required(request.repairNotes(), "What was repaired is required.");
        var damageCause= required(request.damageCause(), "The cause of the damage is required.");
        var locked= tickets.lock(ticketId).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        if (locked.status() == TicketStatus.CLOSED) {
            throw new TicketConflictException("The ticket is already closed.");
        }
        if (locked.status() == TicketStatus.OPEN) {
            throw new TicketConflictException("The ticket must be taken before it is closed.");
        }
        var technician= technicians.findByEmail(technicianEmail)
                .orElseThrow(() -> new InvalidTicketException("Technician not found."));
        if (!Objects.equals(locked.assigneeId(), technician.id())) {
            throw new TicketConflictException("The ticket is assigned to another technician.");
        }
        var ticket= tickets.find(locked.id()).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        var vehicle= vehicles.lock(ticket.vehicleCode())
                .orElseThrow(() -> new TicketNotFoundException("Vehicle not found"));
        // A fault reported during a trip leaves the trip going: returning the vehicle to service now would let someone
        // else book it while it is still being ridden (BR10). The vehicle is locked, so the trip cannot end meanwhile.
        if (trips.vehicleInTrip(vehicle.code())) {
            throw new TicketConflictException("The vehicle is still in a trip. Close the ticket after the trip ends.");
        }
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var vehicleState= vehicles.returnToService(vehicle, technicianEmail, now);
        var withinSla= !now.isAfter(ticket.slaDeadline());
        tickets.close(locked.id(), repairNotes, damageCause, now, withinSla);
        return new ClosedTicket(locked.id(), ticket.vehicleCode(), TicketStatus.CLOSED, now, ticket.slaDeadline(),
                withinSla, repairNotes, damageCause, vehicleState);
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidTicketException(message);
        }
        return value.strip();
    }
}

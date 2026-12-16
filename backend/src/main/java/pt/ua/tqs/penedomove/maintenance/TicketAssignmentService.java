package pt.ua.tqs.penedomove.maintenance;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assigns tickets to technicians and keeps the record of every change. An admin reassigning a ticket (US10.2) and a
 * technician taking one (US10.3) follow the same rules. The ticket row is locked first, so two changes at the same
 * time are made one after the other and each records the technician the other one left.
 */
@Service
class TicketAssignmentService {

    private final TicketRepository tickets;
    private final Technicians technicians;
    private final Clock clock;

    TicketAssignmentService(TicketRepository tickets, Technicians technicians, Clock clock) {
        this.tickets= tickets;
        this.technicians= technicians;
        this.clock= clock;
    }

    /** Assigns the ticket to the technician; {@code author} is the email of who makes the change. */
    @Transactional
    void assign(String ticketId, String technicianId, String author) {
        if (technicianId == null || technicianId.isBlank()) {
            throw new InvalidTicketException("The technician is required.");
        }
        var ticket= tickets.lock(ticketId).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        if (ticket.status() == TicketStatus.CLOSED) {
            throw new TicketConflictException("A closed ticket cannot be assigned.");
        }
        var technician= technicians.find(technicianId.strip())
                .orElseThrow(() -> new InvalidTicketException("Technician not found."));
        if (!technician.technician()) {
            throw new InvalidTicketException("The account is not a technician.");
        }
        if (!technician.active()) {
            throw new InvalidTicketException("The technician is not active.");
        }
        if (Objects.equals(ticket.assigneeId(), technician.id())) {
            throw new TicketConflictException("The ticket is already assigned to this technician.");
        }
        // Read after the lock: a change that waited for another one is recorded after it. Postgres keeps microseconds.
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        tickets.assign(ticket.id(), ticket.assigneeId(), technician.id(), author, now);
    }

    @Transactional
    void take(String ticketId, String technicianEmail) {
        var ticket= tickets.lock(ticketId).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        if (ticket.status() == TicketStatus.CLOSED) {
            throw new TicketConflictException("A closed ticket cannot be taken.");
        }
        if (ticket.status() == TicketStatus.ASSIGNED) {
            throw new TicketConflictException("The ticket is already assigned.");
        }
        var technician= technicians.findByEmail(technicianEmail)
                .orElseThrow(() -> new InvalidTicketException("Technician not found."));
        assign(ticket.id(), technician.id(), technicianEmail);
    }

    List<TicketAssignment> history(String ticketId) {
        var ticket= tickets.find(ticketId).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        return tickets.assignments(ticket.id());
    }

    List<AccountRef> technicians() {
        return technicians.active();
    }
}

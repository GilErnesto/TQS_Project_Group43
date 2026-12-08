package pt.ua.tqs.penedomove.maintenance;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/** The open tickets of every client, by deadline, each with its time left and urgency. */
@Service
class TicketBoardService {

    private final TicketRepository tickets;
    private final UrgencyPolicy urgency;
    private final Clock clock;

    TicketBoardService(TicketRepository tickets, UrgencyPolicy urgency, Clock clock) {
        this.tickets= tickets;
        this.urgency= urgency;
        this.clock= clock;
    }

    /** The OPEN and ASSIGNED tickets, soonest deadline first; only those with one of {@code only}, unless it is empty. */
    List<TicketView> open(Set<Urgency> only) {
        var now= clock.instant();
        return tickets.openTickets().stream()
                .map(ticket -> view(ticket, now))
                .filter(view -> only.isEmpty() || only.contains(view.urgency()))
                .toList();
    }

    TicketView view(String id) {
        return tickets.summary(id)
                .map(ticket -> view(ticket, clock.instant()))
                .orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
    }

    private TicketView view(TicketSummary ticket, Instant now) {
        return new TicketView(ticket.id(), ticket.vehicleCode(), ticket.hubCode(), ticket.clientName(),
                ticket.faultCode(), ticket.severity(), ticket.status(), ticket.openedAt(), ticket.slaDeadline(),
                urgency.minutesLeft(ticket.slaDeadline(), now), urgency.urgency(ticket.slaDeadline(), now),
                ticket.assignee());
    }
}

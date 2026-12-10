package pt.ua.tqs.penedomove.maintenance;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TicketBillingService {

    private final TicketRepository tickets;

    TicketBillingService(TicketRepository tickets) {
        this.tickets= tickets;
    }

    @Transactional
    TicketBilling mark(String ticketId, Billing billing) {
        if (billing == null) {
            throw new InvalidTicketException("The billing is required.");
        }
        var locked= tickets.lock(ticketId).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        if (locked.status() != TicketStatus.CLOSED) {
            throw new TicketConflictException("Only a closed ticket can be marked free or charged.");
        }
        var ticket= tickets.find(locked.id()).orElseThrow(() -> new TicketNotFoundException("Ticket not found"));
        ChargedTrip trip= null;
        if (billing == Billing.CHARGED) {
            trip= tickets.lastTripBefore(ticket.vehicleCode(), ticket.openedAt()).orElseThrow(() -> new TicketConflictException(
                    "The vehicle has no trip before this ticket, so the repair cannot be charged."));
        }
        tickets.markBilling(locked.id(), billing, trip == null ? null : trip.id());
        return new TicketBilling(locked.id(), ticket.vehicleCode(), billing, trip);
    }

    List<ClosedTicketView> closed() {
        return tickets.closedTickets();
    }
}

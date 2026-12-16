package pt.ua.tqs.penedomove.maintenance;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
class OrganisationTicketService implements OrganisationTickets {

    private final TicketRepository tickets;

    OrganisationTicketService(TicketRepository tickets) {
        this.tickets= tickets;
    }

    @Override
    public List<ClientTicket> list(String clientId, Set<TicketStatus> only) {
        return tickets.clientTickets(clientId, only);
    }

    @Override
    public Optional<ClientTicketDetail> find(String clientId, String ticketId) {
        return tickets.clientTicket(clientId, ticketId);
    }
}

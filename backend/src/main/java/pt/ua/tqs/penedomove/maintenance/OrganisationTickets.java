package pt.ua.tqs.penedomove.maintenance;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Port to the maintenance tickets of one client's vehicles, for its managers. */
public interface OrganisationTickets {

    /** The client's tickets, newest first; only those with one of {@code only}, unless it is empty. */
    List<ClientTicket> list(String clientId, Set<TicketStatus> only);

    /** The ticket, if it belongs to one of the client's vehicles. */
    Optional<ClientTicketDetail> find(String clientId, String ticketId);
}

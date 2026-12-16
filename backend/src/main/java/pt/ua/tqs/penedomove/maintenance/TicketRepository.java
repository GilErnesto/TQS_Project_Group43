package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

interface TicketRepository {

    /** The id of the vehicle's OPEN or ASSIGNED ticket, if it has one. */
    Optional<String> openTicketOf(String vehicleCode);

    /** Stores a new ticket; fails with a {@link TicketConflictException} if the vehicle already has an open one. */
    void add(MaintenanceTicket ticket, String openedBy);

    Optional<MaintenanceTicket> find(String id);

    /** The OPEN and ASSIGNED tickets of every client, soonest deadline first. */
    List<TicketSummary> openTickets();

    /** The ticket with what the lists show about it, whatever its status. */
    Optional<TicketSummary> summary(String id);

    /** Locks the ticket row until the end of the transaction; empty if there is no such ticket. */
    Optional<LockedTicket> lock(String id);

    /**
     * Makes the ticket ASSIGNED to {@code toTechnicianId} and records the change; {@code fromTechnicianId} is the
     * previous technician or null, {@code author} the email of who made the change.
     */
    void assign(String ticketId, String fromTechnicianId, String toTechnicianId, String author, Instant at);

    void close(String ticketId, String repairNotes, String damageCause, Instant at, boolean withinSla);

    Optional<ChargedTrip> lastTripBefore(String vehicleCode, Instant before);

    void markBilling(String ticketId, Billing billing, String chargedTripId);

    /** The CLOSED tickets of every client, most recently closed first, with the billing decision. */
    List<ClosedTicketView> closedTickets();

    /** The changes of the ticket's technician, oldest first. */
    List<TicketAssignment> assignments(String ticketId);

    /** The tickets of the client's vehicles, newest first; only those with one of {@code only}, unless it is empty. */
    List<ClientTicket> clientTickets(String clientId, Set<TicketStatus> only);

    /** The ticket, if its vehicle belongs to the client. */
    Optional<ClientTicketDetail> clientTicket(String clientId, String ticketId);
}

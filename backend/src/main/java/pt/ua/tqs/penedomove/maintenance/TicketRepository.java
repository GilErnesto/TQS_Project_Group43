package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;

interface TicketRepository {

    /** The id of the vehicle's OPEN or ASSIGNED ticket, if it has one. */
    Optional<String> openTicketOf(String vehicleCode);

    /** Stores a new ticket; fails with a {@link TicketConflictException} if the vehicle already has an open one. */
    void add(MaintenanceTicket ticket, String openedBy);

    Optional<MaintenanceTicket> find(String id);
}

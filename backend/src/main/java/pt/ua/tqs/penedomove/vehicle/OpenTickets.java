package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

/** Port to the maintenance tickets: a vehicle with an OPEN or ASSIGNED ticket stays in maintenance. */
public interface OpenTickets {

    boolean hasOpenTicket(String vehicleCode);

    /**
     * Closes the vehicle's open ticket on behalf of an admin, not of the maintenance team: it is marked as such and has
     * no SLA result.
     */
    void closeOpenTicket(String vehicleCode, String note, Instant at);
}

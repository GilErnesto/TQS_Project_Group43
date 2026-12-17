package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

/** Port to the maintenance tickets: a vehicle with an OPEN or ASSIGNED ticket stays in maintenance. */
public interface OpenTickets {

    boolean hasOpenTicket(String vehicleCode);

    void closeOpenTicket(String vehicleCode, String note, Instant at);
}

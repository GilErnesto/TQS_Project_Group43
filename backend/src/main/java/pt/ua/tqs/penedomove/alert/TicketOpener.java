package pt.ua.tqs.penedomove.alert;

import pt.ua.tqs.penedomove.maintenance.Severity;

/** Port to the maintenance tickets: opens a ticket for the alert's vehicle and returns the ticket id. */
public interface TicketOpener {

    String open(FaultAlert alert, Severity severity, String openedBy);
}

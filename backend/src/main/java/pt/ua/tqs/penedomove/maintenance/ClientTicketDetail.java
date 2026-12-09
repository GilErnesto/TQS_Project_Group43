package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;

/** A {@link ClientTicket} with what was repaired and why; both are null until the ticket is closed. */
public record ClientTicketDetail(
        String id,
        String vehicleCode,
        String hubCode,
        String faultCode,
        Severity severity,
        TicketStatus status,
        Instant openedAt,
        Instant slaDeadline,
        Instant closedAt,
        Boolean closedWithinSla,
        String repairNotes,
        String damageCause) {
}

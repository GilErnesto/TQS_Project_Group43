package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;

/** What a client manager sees of a ticket; {@code closedWithinSla} is null until it is closed. */
public record ClientTicket(
        String id,
        String vehicleCode,
        String hubCode,
        String faultCode,
        Severity severity,
        TicketStatus status,
        Instant openedAt,
        Instant slaDeadline,
        Instant closedAt,
        Boolean closedWithinSla) {
}

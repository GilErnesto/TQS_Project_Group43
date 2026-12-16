package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;

/** A ticket with what the lists show about it; {@code hubCode} and {@code assignee} may be null. */
record TicketSummary(
        String id,
        String vehicleCode,
        String hubCode,
        String clientName,
        String faultCode,
        Severity severity,
        TicketStatus status,
        Instant openedAt,
        Instant slaDeadline,
        AccountRef assignee) {
}

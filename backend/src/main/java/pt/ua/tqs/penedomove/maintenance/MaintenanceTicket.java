package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;

public record MaintenanceTicket(
        String id,
        String vehicleCode,
        String hubCode,
        String faultCode,
        Severity severity,
        TicketStatus status,
        Instant openedAt,
        Instant slaDeadline) {
}

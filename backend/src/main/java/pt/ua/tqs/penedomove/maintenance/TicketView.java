package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** An open ticket in a list, with the time left before its deadline and how urgent it is. */
public record TicketView(
        String id,
        String vehicleCode,
        String hubCode,
        String clientName,
        String faultCode,
        Severity severity,
        TicketStatus status,
        Instant openedAt,
        Instant slaDeadline,
        @Schema(description= "Whole minutes left before slaDeadline, rounded down; negative once the deadline has passed")
        long timeLeft,
        Urgency urgency,
        @Schema(nullable= true) AccountRef assignee) {
}

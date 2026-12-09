package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

record ClosedTicketView(
        String id,
        String vehicleCode,
        @Schema(nullable= true) String hubCode,
        String clientName,
        String faultCode,
        Severity severity,
        Instant openedAt,
        Instant closedAt,
        boolean closedWithinSla,
        @Schema(nullable= true) String repairNotes,
        @Schema(nullable= true) String damageCause,
        Billing billing,
        @Schema(nullable= true) ChargedTrip chargedTrip) {
}

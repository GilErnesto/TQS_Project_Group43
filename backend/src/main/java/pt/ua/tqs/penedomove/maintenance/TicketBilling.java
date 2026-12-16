package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;

public record TicketBilling(
        String ticketId,
        String vehicleCode,
        Billing billing,
        @Schema(nullable= true) ChargedTrip chargedTrip) {
}

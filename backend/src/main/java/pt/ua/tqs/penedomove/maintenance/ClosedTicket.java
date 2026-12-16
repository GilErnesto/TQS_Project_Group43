package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.VehicleState;

public record ClosedTicket(
        String id,
        String vehicleCode,
        TicketStatus status,
        Instant closedAt,
        Instant slaDeadline,
        boolean closedWithinSla,
        String repairNotes,
        String damageCause,
        VehicleState vehicleState) {
}

package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record VehicleHistoryEntry(
        VehicleState from,
        VehicleState to,
        String hubCode,
        StateChangeCause cause,
        String changedBy,
        Instant changedAt) {
}

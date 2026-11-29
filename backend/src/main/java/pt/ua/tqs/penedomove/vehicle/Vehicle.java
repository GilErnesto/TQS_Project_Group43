package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record Vehicle(String id, VehicleState state, int batteryPercent, Instant lastReadingAt, String clientId, boolean residentOnly) {
}

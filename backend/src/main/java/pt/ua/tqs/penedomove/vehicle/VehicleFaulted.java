package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record VehicleFaulted(String vehicleId, String hubId, String faultCode, Instant readingAt) {
}

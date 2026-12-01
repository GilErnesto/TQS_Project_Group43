package pt.ua.tqs.penedomove.vehicle;

import java.time.Instant;

public record VehiclePositionReported(String vehicleId, double lat, double lon, Instant readingAt) {
}

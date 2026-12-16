package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** A vehicle in maintenance where it was last seen, or at its hub; {@code alertFaultCode} is the latest open alert's. */
record VehicleInMaintenance(
        String code,
        VehicleType type,
        String hubCode,
        Double lat,
        Double lon,
        Instant lastReadingAt,
        String alertFaultCode) {
}

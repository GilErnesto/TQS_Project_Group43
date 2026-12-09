package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** A vehicle in maintenance on the technician's map, with its open ticket when it has one. */
public record VehicleToRepair(
        String code,
        VehicleType type,
        @Schema(nullable= true) String hubCode,
        @Schema(nullable= true, description= "Last reported latitude, or the hub's when the vehicle never reported one")
        Double lat,
        @Schema(nullable= true, description= "Last reported longitude, or the hub's when the vehicle never reported one")
        Double lon,
        @Schema(nullable= true) Instant lastReadingAt,
        @Schema(nullable= true, description= "The open ticket's fault, or the latest open alert's") String faultCode,
        @Schema(nullable= true) TicketView ticket) {
}

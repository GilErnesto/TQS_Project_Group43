package pt.ua.tqs.penedomove.route;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * How long a path takes to someone in a hurry: the distance at the commuting speed plus the time lost climbing, which
 * depends on the vehicle. Going down is not faster than the flat, so as not to promise a speed that is not safe.
 */
@Component
class CommutePace {

    private static final double METRES_PER_KM= 1000;
    private static final double CLIMB_UNIT_METRES= 100;
    private static final int MINUTES_PER_HOUR= 60;

    private final double speedKmh;
    private final double bikePerClimb;
    private final double scooterPerClimb;

    CommutePace(
            @Value("${penedomove.route.commute-speed-kmh:20}") double speedKmh,
            @Value("${penedomove.route.e-bike.minutes-per-100m-climb:3}") double bikePerClimb,
            @Value("${penedomove.route.e-scooter.minutes-per-100m-climb:4}") double scooterPerClimb) {
        this.speedKmh= speedKmh;
        this.bikePerClimb= bikePerClimb;
        this.scooterPerClimb= scooterPerClimb;
    }

    double minutes(Path path, VehicleType type) {
        var onTheFlat= path.lengthMetres() / METRES_PER_KM / speedKmh * MINUTES_PER_HOUR;
        var perClimb= switch (type) {
            case E_BIKE -> bikePerClimb;
            case E_SCOOTER -> scooterPerClimb;
        };
        return onTheFlat + path.climbMetres() / CLIMB_UNIT_METRES * perClimb;
    }
}

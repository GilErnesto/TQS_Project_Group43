package pt.ua.tqs.penedomove.route;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * How long a path takes at the pace of a scenic ride, and how much battery it uses. The battery is an estimate from
 * the distance and the metres climbed; going down gives nothing back. Both round up, so as not to promise too much.
 */
@Component
class RideEstimator {

    private static final double METRES_PER_KM= 1000;
    private static final double CLIMB_UNIT_METRES= 100;
    private static final int MINUTES_PER_HOUR= 60;

    private final double speedKmh;
    private final double bikePerKm;
    private final double bikePerClimb;
    private final double scooterPerKm;
    private final double scooterPerClimb;

    RideEstimator(
            @Value("${penedomove.route.scenic-speed-kmh:12}") double speedKmh,
            @Value("${penedomove.route.battery.e-bike.percent-per-km:2}") double bikePerKm,
            @Value("${penedomove.route.battery.e-bike.percent-per-100m-climb:5}") double bikePerClimb,
            @Value("${penedomove.route.battery.e-scooter.percent-per-km:3}") double scooterPerKm,
            @Value("${penedomove.route.battery.e-scooter.percent-per-100m-climb:7}") double scooterPerClimb) {
        this.speedKmh= speedKmh;
        this.bikePerKm= bikePerKm;
        this.bikePerClimb= bikePerClimb;
        this.scooterPerKm= scooterPerKm;
        this.scooterPerClimb= scooterPerClimb;
    }

    int minutes(Path path) {
        return (int) Math.ceil(path.lengthMetres() / METRES_PER_KM / speedKmh * MINUTES_PER_HOUR);
    }

    int batteryPercent(Path path, VehicleType type) {
        var km= path.lengthMetres() / METRES_PER_KM;
        var climbs= path.climbMetres() / CLIMB_UNIT_METRES;
        return (int) Math.ceil(switch (type) {
            case E_BIKE -> km * bikePerKm + climbs * bikePerClimb;
            case E_SCOOTER -> km * scooterPerKm + climbs * scooterPerClimb;
        });
    }
}

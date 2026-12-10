package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;

/** Trips in progress, as maintenance needs them. */
interface RiderTrips {

    /** The vehicle of the rider's own trip in progress: the one they can report a fault from. */
    Optional<String> vehicleOfActiveTrip(String email);

    /** Whether someone is riding the vehicle now: its ticket cannot be closed until the trip ends (BR10). */
    boolean vehicleInTrip(String vehicleCode);
}

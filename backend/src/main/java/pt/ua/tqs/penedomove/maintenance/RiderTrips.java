package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;

/** The trip a rider can report a fault from: their own, while it is in progress. */
interface RiderTrips {

    Optional<String> vehicleOfActiveTrip(String email);
}

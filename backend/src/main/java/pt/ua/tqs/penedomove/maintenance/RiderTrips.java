package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;

/** The trips a rider can report a fault from: their own, once ended. */
interface RiderTrips {

    Optional<String> vehicleOfEndedTrip(String email, String tripId);
}

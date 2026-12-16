package pt.ua.tqs.penedomove.route;

import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;

/**
 * The fastest routes to get somewhere (US5.2): they follow approved paths from the vehicle's hub to the hub closest to
 * the destination, within what the battery allows and the client's maximum duration, the quickest first. The time
 * counts the slope, so a longer flat way can be ahead of a shorter steep one.
 */
@Service
class FastestRouteService {

    private static final double MAXIMUM_LATITUDE= 90;
    private static final double MAXIMUM_LONGITUDE= 180;

    private final ReadyRides rides;
    private final PathNetwork network;
    private final CommutePace pace;
    private final RideEstimator estimator;
    private final int maximumSuggestions;

    FastestRouteService(
            ReadyRides rides,
            PathNetwork network,
            CommutePace pace,
            RideEstimator estimator,
            @Value("${penedomove.route.suggestions:3}") int maximumSuggestions) {
        this.rides= rides;
        this.network= network;
        this.pace= pace;
        this.estimator= estimator;
        this.maximumSuggestions= maximumSuggestions;
    }

    /**
     * @return the fastest routes first, or an empty list if the hub closest to the destination is out of the vehicle's
     *         reach or is the one where the vehicle already is
     * @throws RouteException if the destination is not a place, the user cannot see the vehicle, or it is not at a hub
     *                        ready to be used
     */
    @Transactional(readOnly= true)
    public List<SuggestedRoute> suggest(String userEmail, String vehicleCode, Location destination) {
        requirePlace(destination);
        var ride= rides.of(userEmail, vehicleCode);
        var type= ride.vehicle().type();

        return RouteFinder.find(ride.start(), closestTo(destination, ride), network.approved(),
                        path -> pace.minutes(path, type) <= ride.maximumMinutes()
                                && estimator.batteryPercent(path, type) <= ride.batteryToSpendPercent())
                .stream()
                .sorted(Comparator.comparingDouble(route -> pace.minutes(route.path(), type)))
                .limit(maximumSuggestions)
                .map(route -> SuggestedRoute.of(route, (int) Math.ceil(pace.minutes(route.path(), type)),
                        estimator.batteryPercent(route.path(), type)))
                .toList();
    }

    /** None when it is the hub of departure: a loop back to it would be a way to get nowhere. */
    private static List<Hub> closestTo(Location destination, ReadyRide ride) {
        return ride.ends().stream()
                .min(Comparator.comparingDouble(hub -> Distance.metres(destination, hub.location())))
                .filter(hub -> !hub.code().equals(ride.start().code()))
                .stream()
                .toList();
    }

    private static void requirePlace(Location place) {
        var valid= Math.abs(place.lat()) <= MAXIMUM_LATITUDE && Math.abs(place.lon()) <= MAXIMUM_LONGITUDE;
        if (!valid) {
            throw RouteException.invalid("The destination is out of range.");
        }
    }
}

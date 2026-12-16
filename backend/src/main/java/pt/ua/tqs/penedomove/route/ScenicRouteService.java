package pt.ua.tqs.penedomove.route;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scenic routes for someone about to ride a vehicle (US5.1): they start at the vehicle's hub, follow approved paths
 * and end at a hub of the same client, within what the battery allows and the client's maximum duration. The ones with
 * more to see come first, however long they take; a route with nothing to see is not scenic and is left out.
 */
@Service
class ScenicRouteService {

    private static final Comparator<Route> MOST_SCENIC_FIRST= Comparator
            .comparingInt((Route route) -> route.path().pointsOfInterest().size())
            .thenComparingLong(ScenicRouteService::viewpoints)
            .reversed()
            .thenComparingDouble(route -> route.path().lengthMetres());

    private final ReadyRides rides;
    private final PathNetwork network;
    private final RideEstimator estimator;
    private final int maximumSuggestions;

    ScenicRouteService(
            ReadyRides rides,
            PathNetwork network,
            RideEstimator estimator,
            @Value("${penedomove.route.suggestions:3}") int maximumSuggestions) {
        this.rides= rides;
        this.network= network;
        this.estimator= estimator;
        this.maximumSuggestions= maximumSuggestions;
    }

    /**
     * @return the most scenic routes first, or an empty list if no scenic route is within the vehicle's reach
     * @throws RouteException if the user cannot see the vehicle, or it is not at a hub ready to be used
     */
    @Transactional(readOnly= true)
    public List<SuggestedRoute> suggest(String userEmail, String vehicleCode) {
        var ride= rides.of(userEmail, vehicleCode);
        var type= ride.vehicle().type();

        var routes= RouteFinder.find(ride.start(), ride.ends(), network.approved(),
                path -> estimator.minutes(path) <= ride.maximumMinutes()
                        && estimator.batteryPercent(path, type) <= ride.batteryToSpendPercent());

        var suggested= new HashSet<Set<String>>();
        return routes.stream()
                .filter(route -> !route.path().pointsOfInterest().isEmpty())
                .sorted(MOST_SCENIC_FIRST)
                // a loop is found once in each direction
                .filter(route -> suggested.add(route.path().segmentIds()))
                .limit(maximumSuggestions)
                .map(route -> SuggestedRoute.of(
                        route, estimator.minutes(route.path()), estimator.batteryPercent(route.path(), type)))
                .toList();
    }

    private static long viewpoints(Route route) {
        return route.path().pointsOfInterest().stream().filter(point -> point.kind() == PointKind.VIEWPOINT).count();
    }
}

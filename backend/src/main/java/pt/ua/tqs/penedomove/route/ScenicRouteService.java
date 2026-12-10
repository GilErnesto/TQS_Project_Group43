package pt.ua.tqs.penedomove.route;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

/**
 * Scenic routes for someone about to ride a vehicle (US5.1): they start at the vehicle's hub, follow approved paths
 * and end at a hub of the same client, within what the battery allows and the client's maximum duration. The ones with
 * more to see come first, however long they take; a route with nothing to see is not scenic and is left out.
 */
@Service
class ScenicRouteService {

    private static final Set<VehicleState> BOOKABLE_OR_BOOKED= Set.of(VehicleState.AVAILABLE, VehicleState.RESERVED);

    private static final Comparator<Route> MOST_SCENIC_FIRST= Comparator
            .comparingInt((Route route) -> route.path().pointsOfInterest().size())
            .thenComparingLong(ScenicRouteService::viewpoints)
            .reversed()
            .thenComparingDouble(route -> route.path().lengthMetres());

    private final AccountRepository accounts;
    private final ResidentService residents;
    private final VehicleRegistry vehicles;
    private final VehicleUse vehicleUse;
    private final HubRepository hubs;
    private final PathNetwork network;
    private final DurationLimits limits;
    private final RideEstimator estimator;
    private final int safetyMarginPercent;
    private final int maximumSuggestions;

    ScenicRouteService(
            AccountRepository accounts,
            ResidentService residents,
            VehicleRegistry vehicles,
            VehicleUse vehicleUse,
            HubRepository hubs,
            PathNetwork network,
            DurationLimits limits,
            RideEstimator estimator,
            @Value("${penedomove.route.battery.safety-margin-percent:5}") int safetyMarginPercent,
            @Value("${penedomove.route.suggestions:3}") int maximumSuggestions) {
        this.accounts= accounts;
        this.residents= residents;
        this.vehicles= vehicles;
        this.vehicleUse= vehicleUse;
        this.hubs= hubs;
        this.network= network;
        this.limits= limits;
        this.estimator= estimator;
        this.safetyMarginPercent= safetyMarginPercent;
        this.maximumSuggestions= maximumSuggestions;
    }

    /**
     * @return the most scenic routes first, or an empty list if no scenic route is within the vehicle's reach
     * @throws RouteException if the user cannot see the vehicle, or it is not at a hub ready to be used
     */
    @Transactional(readOnly= true)
    public List<SuggestedRoute> suggest(String userEmail, String vehicleCode) {
        var vehicle= vehicles.find(vehicleCode.strip().toUpperCase(Locale.ROOT))
                .filter(found -> permitted(userEmail, found))
                .orElseThrow(() -> RouteException.notFound("Vehicle not found."));
        var start= hubOf(vehicle);
        var maximumMinutes= limits.maximumMinutes(vehicle.clientId())
                .orElseThrow(() -> RouteException.conflict("The vehicle's client has not set its rules of use yet."));
        var batteryToSpend= vehicle.batteryPercent() - safetyMarginPercent;

        var routes= RouteFinder.find(start, endsFor(vehicle, start), network.approved(),
                path -> estimator.minutes(path) <= maximumMinutes
                        && estimator.batteryPercent(path, vehicle.type()) <= batteryToSpend);

        var suggested= new HashSet<Set<String>>();
        return routes.stream()
                .filter(route -> !route.path().pointsOfInterest().isEmpty())
                .sorted(MOST_SCENIC_FIRST)
                // a loop is found once in each direction
                .filter(route -> suggested.add(route.path().segmentIds()))
                .limit(maximumSuggestions)
                .map(route -> describe(route, vehicle))
                .toList();
    }

    private boolean permitted(String userEmail, RegisteredVehicle vehicle) {
        var account= accounts.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."));
        var profile= residents.isApprovedResident(account.id(), vehicle.clientId())
                ? UserProfile.RESIDENT : UserProfile.TOURIST;
        return vehicleUse.permitted(vehicle, profile);
    }

    private Hub hubOf(RegisteredVehicle vehicle) {
        if (vehicle.hubCode() == null || !BOOKABLE_OR_BOOKED.contains(vehicle.state())) {
            throw notReady();
        }
        return hubs.find(vehicle.hubCode()).orElseThrow(ScenicRouteService::notReady);
    }

    private static RouteException notReady() {
        return RouteException.conflict("The vehicle is not at a hub ready to be used.");
    }

    /** The hubs where the trip could end: those with free space, and its own, where it leaves a space. */
    private List<Hub> endsFor(RegisteredVehicle vehicle, Hub start) {
        return hubs.findAll(vehicle.clientId()).stream()
                .filter(hub -> hub.code().equals(start.code()) || hub.vehicles() < hub.capacity())
                .toList();
    }

    private static long viewpoints(Route route) {
        return route.path().pointsOfInterest().stream().filter(point -> point.kind() == PointKind.VIEWPOINT).count();
    }

    private SuggestedRoute describe(Route route, RegisteredVehicle vehicle) {
        var path= route.path();
        return new SuggestedRoute(route.endHub().code(), route.endHub().name(), Math.round(path.lengthMetres()),
                Math.round(path.climbMetres()), estimator.minutes(path), estimator.batteryPercent(path, vehicle.type()),
                path.pointsOfInterest(), path.points());
    }
}

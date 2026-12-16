package pt.ua.tqs.penedomove.route;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import pt.ua.tqs.penedomove.hub.Location;

/** A route as the user sees it: where it ends, what it takes, what there is to see and the line to draw. */
record SuggestedRoute(
        String endHubCode,
        String endHubName,
        long distanceMetres,
        long climbMetres,
        int estimatedMinutes,
        @Schema(description= "Battery the ride is expected to use, in percentage points") int estimatedBatteryPercent,
        @Schema(description= "In the order the rider meets them") List<PointOfInterest> pointsOfInterest,
        @Schema(description= "The line of the route, from the vehicle's hub to the last one") List<Location> path) {

    static SuggestedRoute of(Route route, int minutes, int batteryPercent) {
        var path= route.path();
        return new SuggestedRoute(route.endHub().code(), route.endHub().name(), Math.round(path.lengthMetres()),
                Math.round(path.climbMetres()), minutes, batteryPercent, path.pointsOfInterest(), path.points());
    }
}

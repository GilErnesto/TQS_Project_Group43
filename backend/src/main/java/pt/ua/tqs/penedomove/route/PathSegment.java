package pt.ua.tqs.penedomove.route;

import java.util.List;
import pt.ua.tqs.penedomove.hub.Location;

/**
 * A stretch of path in the direction it is ridden: {@code slopePct} is positive uphill, and the points of interest
 * beside it are in the order the rider meets them.
 */
record PathSegment(
        String id,
        List<Location> points,
        double lengthMetres,
        double slopePct,
        List<PointOfInterest> pointsOfInterest) {

    Location start() {
        return points.getFirst();
    }

    Location end() {
        return points.getLast();
    }

    /** The same stretch ridden the other way: what went up goes down. */
    PathSegment reversed() {
        return new PathSegment(id, points.reversed(), lengthMetres, -slopePct, pointsOfInterest.reversed());
    }

    /** Metres gained riding it; going down gains nothing. */
    double climbMetres() {
        return Math.max(0, lengthMetres * slopePct / 100);
    }
}

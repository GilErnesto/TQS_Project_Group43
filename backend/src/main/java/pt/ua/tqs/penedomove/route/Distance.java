package pt.ua.tqs.penedomove.route;

import pt.ua.tqs.penedomove.hub.Location;

/** Straight-line distances. Over the few kilometres of a trip the earth is flat enough to measure with Pythagoras. */
final class Distance {

    private static final double METRES_PER_DEGREE= 111_320;

    static double metres(Location a, Location b) {
        var north= (a.lat() - b.lat()) * METRES_PER_DEGREE;
        var east= (a.lon() - b.lon()) * METRES_PER_DEGREE * Math.cos(Math.toRadians(a.lat()));
        return Math.hypot(north, east);
    }

    private Distance() {
    }
}

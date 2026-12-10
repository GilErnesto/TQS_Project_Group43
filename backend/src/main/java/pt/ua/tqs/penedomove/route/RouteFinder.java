package pt.ua.tqs.penedomove.route;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;

/**
 * Every way to ride from a hub to a hub over a network of paths. Stretches join where their ends are in the same
 * place, and can be ridden in both directions. A route never takes a stretch twice nor passes twice by the same place,
 * except to finish where it started.
 *
 * <p>It tries all the combinations, which suits a network of some tens of stretches: {@code rideable} cuts the paths
 * that are already too long, so the farther a vehicle can go, the more there is to try.
 */
final class RouteFinder {

    /** Ends closer than this are the same place, so that a hub does not have to be exactly on the path. */
    private static final double SAME_PLACE_METRES= 25;
    private static final double METRES_PER_DEGREE= 111_320;

    private final List<Hub> ends;
    private final List<PathSegment> network;
    private final Predicate<Path> rideable;
    private final List<Route> found= new ArrayList<>();

    /** The routes from {@code start} to any of {@code ends}, in no particular order, whose whole path is rideable. */
    static List<Route> find(Hub start, List<Hub> ends, List<PathSegment> network, Predicate<Path> rideable) {
        var finder= new RouteFinder(ends, network, rideable);
        finder.extend(Path.EMPTY, start.location(), List.of(start.location()));
        return List.copyOf(finder.found);
    }

    private RouteFinder(List<Hub> ends, List<PathSegment> network, Predicate<Path> rideable) {
        this.ends= ends;
        this.network= network;
        this.rideable= rideable;
    }

    private void extend(Path path, Location at, List<Location> visited) {
        var ridden= path.segmentIds();
        network.stream()
                .filter(segment -> !ridden.contains(segment.id()))
                .flatMap(segment -> Stream.of(segment, segment.reversed()))
                .filter(segment -> samePlace(segment.start(), at))
                .forEach(segment -> ride(path.plus(segment), visited));
    }

    private void ride(Path path, List<Location> visited) {
        if (!rideable.test(path)) {
            return;
        }
        var at= path.segments().getLast().end();
        ends.stream().filter(hub -> samePlace(hub.location(), at)).forEach(hub -> found.add(new Route(path, hub)));
        if (visited.stream().noneMatch(place -> samePlace(place, at))) {
            extend(path, at, Stream.concat(visited.stream(), Stream.of(at)).toList());
        }
    }

    /** Over a few metres the earth is flat enough to measure with Pythagoras. */
    private static boolean samePlace(Location a, Location b) {
        var north= (a.lat() - b.lat()) * METRES_PER_DEGREE;
        var east= (a.lon() - b.lon()) * METRES_PER_DEGREE * Math.cos(Math.toRadians(a.lat()));
        return Math.hypot(north, east) <= SAME_PLACE_METRES;
    }
}

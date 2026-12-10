package pt.ua.tqs.penedomove.route;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import pt.ua.tqs.penedomove.hub.Location;

/** Stretches of path ridden one after the other. */
record Path(List<PathSegment> segments) {

    static final Path EMPTY= new Path(List.of());

    Path plus(PathSegment next) {
        var longer= new ArrayList<>(segments);
        longer.add(next);
        return new Path(List.copyOf(longer));
    }

    Set<String> segmentIds() {
        return segments.stream().map(PathSegment::id).collect(Collectors.toSet());
    }

    double lengthMetres() {
        return segments.stream().mapToDouble(PathSegment::lengthMetres).sum();
    }

    double climbMetres() {
        return segments.stream().mapToDouble(PathSegment::climbMetres).sum();
    }

    /** The whole line, without repeating the point where two stretches meet. */
    List<Location> points() {
        var line= new ArrayList<Location>();
        for (var segment : segments) {
            line.addAll(line.isEmpty() ? segment.points() : segment.points().subList(1, segment.points().size()));
        }
        return List.copyOf(line);
    }

    /** Each point of interest once, even if it is beside two stretches, in the order the rider meets them. */
    List<PointOfInterest> pointsOfInterest() {
        var met= new LinkedHashSet<PointOfInterest>();
        segments.forEach(segment -> met.addAll(segment.pointsOfInterest()));
        return List.copyOf(met);
    }
}

package pt.ua.tqs.penedomove.route;

import java.util.List;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;

/** A small path network for the unit tests, with places about 1 km apart. */
final class Paths {

    static final String CLIENT= "c1";
    static final Location HORTA= new Location(38.50, -28.60);
    static final Location CRUZAMENTO= new Location(38.51, -28.60);
    static final Location FETEIRA= new Location(38.52, -28.60);
    static final Location MONTE= new Location(38.51, -28.59);

    static final Hub HUB_HORTA= new Hub("HUB-H", CLIENT, "Horta", HORTA, 20, 5);
    static final Hub HUB_FETEIRA= new Hub("HUB-F", CLIENT, "Feteira", FETEIRA, 20, 5);

    static final PointOfInterest MIRADOURO= new PointOfInterest("Miradouro", PointKind.VIEWPOINT, 38.51, -28.59);
    static final PointOfInterest MOINHO= new PointOfInterest("Moinho", PointKind.POI, 38.505, -28.60);
    static final PointOfInterest FONTE= new PointOfInterest("Fonte", PointKind.POI, 38.515, -28.60);

    /** One flat kilometre. */
    static PathSegment flat(String id, Location from, Location to, PointOfInterest... beside) {
        return segment(id, from, to, 1000, 0, beside);
    }

    static PathSegment segment(
            String id, Location from, Location to, double metres, double slopePct, PointOfInterest... beside) {
        return new PathSegment(id, List.of(from, to), metres, slopePct, List.of(beside));
    }

    private Paths() {
    }
}

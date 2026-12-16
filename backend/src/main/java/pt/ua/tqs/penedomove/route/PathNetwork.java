package pt.ua.tqs.penedomove.route;

import java.util.List;

/** The paths that may be suggested. */
interface PathNetwork {

    /** Only the stretches approved for e-bikes and e-scooters, each with the points of interest beside it. */
    List<PathSegment> approved();
}

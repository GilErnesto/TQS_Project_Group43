package pt.ua.tqs.penedomove.route;

import pt.ua.tqs.penedomove.hub.Hub;

/** A path that ends at a hub, where the trip can be ended. */
record Route(Path path, Hub endHub) {
}

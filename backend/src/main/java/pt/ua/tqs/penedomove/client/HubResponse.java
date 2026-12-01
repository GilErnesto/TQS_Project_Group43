package pt.ua.tqs.penedomove.client;

import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;

record HubResponse(String code, String name, Location location, int capacity, long vehicles) {

    static HubResponse of(Hub hub) {
        return new HubResponse(hub.code(), hub.name(), hub.location(), hub.capacity(), hub.vehicles());
    }
}

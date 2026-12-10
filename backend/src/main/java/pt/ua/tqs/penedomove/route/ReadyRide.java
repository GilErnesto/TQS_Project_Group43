package pt.ua.tqs.penedomove.route;

import java.util.List;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;

/**
 * A vehicle about to be ridden: the hub it leaves from, the hubs where the trip could end, the longest the client lets
 * it last and the battery that can be spent while keeping the safety margin.
 */
record ReadyRide(
        RegisteredVehicle vehicle, Hub start, List<Hub> ends, int maximumMinutes, int batteryToSpendPercent) {
}

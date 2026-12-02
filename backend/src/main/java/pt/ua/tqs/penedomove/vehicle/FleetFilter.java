package pt.ua.tqs.penedomove.vehicle;

import java.util.Collection;
import java.util.Set;

public record FleetFilter(
        Set<VehicleState> states, Set<String> hubCodes, Set<String> clientIds, Set<VehicleType> types) {

    public FleetFilter {
        states= copy(states);
        hubCodes= copy(hubCodes);
        clientIds= copy(clientIds);
        types= copy(types);
    }

    public static FleetFilter none() {
        return new FleetFilter(Set.of(), Set.of(), Set.of(), Set.of());
    }

    static FleetFilter of(
            Collection<VehicleState> states,
            Collection<String> hubCodes,
            Collection<String> clientIds,
            Collection<VehicleType> types) {
        return new FleetFilter(copy(states), copy(hubCodes), copy(clientIds), copy(types));
    }

    private static <T> Set<T> copy(Collection<T> values) {
        return values == null ? Set.of() : Set.copyOf(values);
    }
}

package pt.ua.tqs.penedomove.kpi;

import java.time.Instant;
import java.util.List;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public interface UsageKpiRepository {

    List<HubUsage> byHub(String clientId, Instant start, Instant end);

    List<VehicleTypeUsage> byVehicleType(String clientId, Instant start, Instant end);

    record HubUsage(String hubCode, String hubName, int capacity, long trips, long secondsInUse) {
    }

    record VehicleTypeUsage(VehicleType type, long vehicles, long trips, long secondsInUse) {
    }
}

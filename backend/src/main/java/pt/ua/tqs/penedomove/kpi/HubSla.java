package pt.ua.tqs.penedomove.kpi;

import java.util.List;

public record HubSla(
        String hubCode, String hubName, Double availabilityPct, boolean belowTarget, List<DayAvailability> days) {
}

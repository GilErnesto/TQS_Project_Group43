package pt.ua.tqs.penedomove.kpi;

import java.time.LocalDate;

public record DayAvailability(LocalDate date, Double availabilityPct, boolean belowTarget) {
}

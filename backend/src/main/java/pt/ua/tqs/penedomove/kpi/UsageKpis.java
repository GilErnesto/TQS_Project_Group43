package pt.ua.tqs.penedomove.kpi;

import java.time.LocalDate;
import java.util.List;

public record UsageKpis(
        KpiPeriod period,
        LocalDate from,
        LocalDate to,
        Usage total,
        List<HubKpi> byHub,
        List<VehicleTypeKpi> byVehicleType) {
}

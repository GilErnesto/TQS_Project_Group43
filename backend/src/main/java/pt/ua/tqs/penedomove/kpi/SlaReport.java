package pt.ua.tqs.penedomove.kpi;

import java.time.LocalDate;
import java.util.List;

public record SlaReport(
        KpiPeriod period,
        LocalDate from,
        LocalDate to,
        SlaTargets targets,
        List<HubSla> hubs,
        TicketSla tickets) {
}

package pt.ua.tqs.penedomove.kpi;

import java.time.LocalDate;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@Service
public class KpiExportService {

    private final UsageKpiService usage;
    private final SlaService sla;
    private final ClientRepository clients;

    KpiExportService(UsageKpiService usage, SlaService sla, ClientRepository clients) {
        this.usage= usage;
        this.sla= sla;
        this.clients= clients;
    }

    public KpiExport export(String clientId, KpiPeriod period, LocalDate date, ExportFormat format) {
        var usageKpis= usage.usage(clientId, period, date);
        var organisation= clients.findById(clientId).map(Client::name).orElse(clientId);
        var report= new KpiReport(organisation, usageKpis, sla.report(clientId, period, date));
        var name= "penedomove-kpis-%s-%s".formatted(usageKpis.from(), usageKpis.to());
        return switch (format) {
            case CSV -> new KpiExport(name + ".csv", "text/csv;charset=UTF-8", CsvKpiWriter.write(report));
            case PDF -> new KpiExport(name + ".pdf", "application/pdf", PdfKpiWriter.write(report));
        };
    }
}

package pt.ua.tqs.penedomove.client;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.UsageKpis;

@RestController
class ClientKpiController {

    private final ClientBackofficeService service;

    ClientKpiController(ClientBackofficeService service) {
        this.service= service;
    }

    @GetMapping("/api/client/kpis")
    UsageKpis kpis(
            @RequestParam KpiPeriod period,
            @RequestParam(required= false) @DateTimeFormat(iso= DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication manager) {
        return service.kpis(manager.getName(), period, date);
    }
}

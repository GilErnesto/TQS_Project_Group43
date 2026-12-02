package pt.ua.tqs.penedomove.client;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.kpi.SlaPeriod;
import pt.ua.tqs.penedomove.kpi.SlaReport;

@RestController
class ClientSlaController {

    private final ClientBackofficeService service;

    ClientSlaController(ClientBackofficeService service) {
        this.service= service;
    }

    @GetMapping("/api/client/sla")
    SlaReport sla(
            @RequestParam SlaPeriod period,
            @RequestParam(required= false) @DateTimeFormat(iso= DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication manager) {
        return service.sla(manager.getName(), period, date);
    }
}

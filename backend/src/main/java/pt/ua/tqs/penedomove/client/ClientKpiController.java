package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.kpi.ExportFormat;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.UsageKpis;

@Tag(name= "Client: KPIs")
@RestController
class ClientKpiController {

    private final ClientBackofficeService service;

    ClientKpiController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "Usage KPIs for a day, week or month")
    @GetMapping("/api/client/kpis")
    UsageKpis kpis(
            @RequestParam KpiPeriod period,
            @RequestParam(required= false) @DateTimeFormat(iso= DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication manager) {
        return service.kpis(manager.getName(), period, date);
    }

    @Operation(summary= "Export the KPIs as CSV or PDF")
    @GetMapping("/api/client/kpis/export")
    ResponseEntity<byte[]> export(
            @RequestParam KpiPeriod period,
            @RequestParam(required= false) @DateTimeFormat(iso= DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam ExportFormat format,
            Authentication manager) {
        var file= service.export(manager.getName(), period, date, format);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }
}

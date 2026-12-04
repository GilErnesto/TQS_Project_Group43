package pt.ua.tqs.penedomove.zone;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: zones")
@RestController
@RequestMapping("/api/admin/zone-alerts")
class ZoneAlertController {

    private final ZoneAlertService service;

    ZoneAlertController(ZoneAlertService service) {
        this.service= service;
    }

    @Operation(summary= "List zone exit alerts")
    @GetMapping
    List<ZoneAlertView> alerts(@RequestParam(defaultValue= "OPEN") ZoneAlertStatus status) {
        return service.alerts(status);
    }

    @Operation(summary= "Close a zone exit alert")
    @PostMapping("/{id}/close")
    ZoneAlertView close(@PathVariable String id, Authentication admin) {
        return service.close(id, admin.getName());
    }
}

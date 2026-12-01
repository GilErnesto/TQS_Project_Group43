package pt.ua.tqs.penedomove.zone;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/zone-alerts")
class ZoneAlertController {

    private final ZoneAlertService service;

    ZoneAlertController(ZoneAlertService service) {
        this.service= service;
    }

    @GetMapping
    List<ZoneAlertView> alerts(@RequestParam(defaultValue= "OPEN") ZoneAlertStatus status) {
        return service.alerts(status);
    }

    @PostMapping("/{id}/close")
    ZoneAlertView close(@PathVariable String id, Authentication admin) {
        return service.close(id, admin.getName());
    }
}

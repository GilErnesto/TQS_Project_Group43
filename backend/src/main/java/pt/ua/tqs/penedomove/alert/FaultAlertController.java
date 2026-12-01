package pt.ua.tqs.penedomove.alert;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/technician/alerts")
class FaultAlertController {

    private final FaultAlertService service;

    FaultAlertController(FaultAlertService service) {
        this.service= service;
    }

    @GetMapping
    List<FaultAlert> openAlerts() {
        return service.openAlerts();
    }

    @PostMapping("/{id}/ticket")
    FaultAlert openTicket(@PathVariable String id) {
        return service.openTicket(id);
    }
}

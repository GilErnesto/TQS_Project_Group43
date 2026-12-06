package pt.ua.tqs.penedomove.alert;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Technician: fault alerts")
@RestController
@RequestMapping("/api/technician/alerts")
class FaultAlertController {

    private final FaultAlertService service;

    FaultAlertController(FaultAlertService service) {
        this.service= service;
    }

    @Operation(summary= "List open fault alerts")
    @GetMapping
    List<FaultAlert> openAlerts() {
        return service.openAlerts();
    }

    @Operation(summary= "Open a maintenance ticket for a fault alert")
    @PostMapping("/{id}/ticket")
    FaultAlert openTicket(
            @PathVariable String id, @RequestBody OpenAlertTicketRequest request, Authentication technician) {
        return service.openTicket(id, request.severity(), technician.getName());
    }
}

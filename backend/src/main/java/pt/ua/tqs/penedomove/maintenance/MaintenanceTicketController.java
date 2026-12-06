package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Technician: maintenance tickets")
@RestController
@RequestMapping("/api/technician/tickets")
class MaintenanceTicketController {

    private final MaintenanceTicketService service;

    MaintenanceTicketController(MaintenanceTicketService service) {
        this.service= service;
    }

    @Operation(summary= "Open a maintenance ticket for a vehicle")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MaintenanceTicket open(@RequestBody OpenTicketRequest request, Authentication technician) {
        return service.open(technician.getName(), request);
    }

    @Operation(summary= "Show a maintenance ticket")
    @GetMapping("/{id}")
    MaintenanceTicket find(@PathVariable String id) {
        return service.find(id);
    }
}

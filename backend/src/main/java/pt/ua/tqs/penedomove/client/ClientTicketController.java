package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.EnumSet;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.maintenance.ClientTicket;
import pt.ua.tqs.penedomove.maintenance.ClientTicketDetail;
import pt.ua.tqs.penedomove.maintenance.TicketStatus;

@Tag(name= "Client: maintenance tickets")
@RestController
@RequestMapping("/api/client/tickets")
class ClientTicketController {

    private final ClientBackofficeService service;

    ClientTicketController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "List the maintenance tickets of the organisation's vehicles, newest first")
    @GetMapping
    List<ClientTicket> tickets(
            @Parameter(description= "Only tickets in one of these states (OPEN, ASSIGNED, CLOSED), comma separated")
            @RequestParam(required= false) List<TicketStatus> status,
            Authentication manager) {
        var only= status == null || status.isEmpty() ? EnumSet.noneOf(TicketStatus.class) : EnumSet.copyOf(status);
        return service.tickets(manager.getName(), only);
    }

    @Operation(summary= "Get one maintenance ticket of the organisation, with the repair and its cause")
    @GetMapping("/{id}")
    ClientTicketDetail ticket(@PathVariable String id, Authentication manager) {
        return service.ticket(manager.getName(), id);
    }
}

package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: maintenance tickets")
@RestController
class AdminTicketBillingController {

    private final TicketBillingService billing;

    AdminTicketBillingController(TicketBillingService billing) {
        this.billing= billing;
    }

    @Operation(summary= "Mark a closed ticket's repair as free or charged; a charged one links the vehicle's last trip")
    @PutMapping("/api/admin/tickets/{id}/billing")
    TicketBilling mark(@PathVariable String id, @RequestBody BillingRequest request) {
        return billing.mark(id, request.billing());
    }

    @Operation(summary= "List the closed tickets of every client, most recently closed first, with their billing")
    @GetMapping("/api/admin/closed-tickets")
    List<ClosedTicketView> closed() {
        return billing.closed();
    }
}

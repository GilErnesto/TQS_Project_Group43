package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: resident requests")
@RestController
@RequestMapping("/api/client/resident-requests")
class ClientResidentController {

    private final ClientBackofficeService service;

    ClientResidentController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "List resident requests of the organisation")
    @GetMapping
    List<ResidentRequestView> requests(Authentication manager) {
        return service.residentRequests(manager.getName());
    }

    @Operation(summary= "Approve a resident request")
    @PostMapping("/{id}/approve")
    ResidentRequestView approve(@PathVariable String id, Authentication manager) {
        return service.approveResident(manager.getName(), id);
    }

    @Operation(summary= "Reject a resident request")
    @PostMapping("/{id}/reject")
    ResidentRequestView reject(@PathVariable String id, Authentication manager) {
        return service.rejectResident(manager.getName(), id);
    }
}

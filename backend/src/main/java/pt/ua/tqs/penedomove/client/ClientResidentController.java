package pt.ua.tqs.penedomove.client;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/client/resident-requests")
class ClientResidentController {

    private final ClientBackofficeService service;

    ClientResidentController(ClientBackofficeService service) {
        this.service= service;
    }

    @GetMapping
    List<ResidentRequestView> requests(Authentication manager) {
        return service.residentRequests(manager.getName());
    }

    @PostMapping("/{id}/approve")
    ResidentRequestView approve(@PathVariable String id, Authentication manager) {
        return service.approveResident(manager.getName(), id);
    }

    @PostMapping("/{id}/reject")
    ResidentRequestView reject(@PathVariable String id, Authentication manager) {
        return service.rejectResident(manager.getName(), id);
    }
}

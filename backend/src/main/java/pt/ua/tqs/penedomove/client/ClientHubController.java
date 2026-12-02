package pt.ua.tqs.penedomove.client;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/client/hubs")
class ClientHubController {

    private final ClientBackofficeService service;

    ClientHubController(ClientBackofficeService service) {
        this.service= service;
    }

    @GetMapping
    List<HubResponse> hubs(Authentication manager) {
        return service.hubs(manager.getName()).stream().map(HubResponse::of).toList();
    }

    @GetMapping("/{code}")
    HubResponse hub(@PathVariable String code, Authentication manager) {
        return HubResponse.of(service.hub(manager.getName(), code));
    }
}

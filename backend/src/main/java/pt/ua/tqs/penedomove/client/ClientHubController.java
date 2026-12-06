package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: hubs")
@RestController
@RequestMapping("/api/client/hubs")
class ClientHubController {

    private final ClientBackofficeService service;

    ClientHubController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "List the organisation's hubs")
    @GetMapping
    List<HubResponse> hubs(Authentication manager) {
        return service.hubs(manager.getName()).stream().map(HubResponse::of).toList();
    }

    @Operation(summary= "Get one hub of the organisation")
    @GetMapping("/{code}")
    HubResponse hub(@PathVariable String code, Authentication manager) {
        return HubResponse.of(service.hub(manager.getName(), code));
    }
}

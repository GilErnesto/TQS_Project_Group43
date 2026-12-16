package pt.ua.tqs.penedomove.vehicle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "User: vehicles")
@RestController
class HubMapController {

    private final HubMapService service;

    HubMapController(HubMapService service) {
        this.service= service;
    }

    @Operation(summary= "Hubs for the map with the available vehicles of each type")
    @GetMapping("/api/user/hubs/map")
    List<HubOnMap> map(@RequestParam(required= false) String clientId, Authentication user) {
        return service.map(user.getName(), clientId);
    }
}

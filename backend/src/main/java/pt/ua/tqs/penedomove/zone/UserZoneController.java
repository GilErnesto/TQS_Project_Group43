package pt.ua.tqs.penedomove.zone;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The zones a user sees on the map (US3.2): the area where the vehicles may be used. */
@Tag(name= "User: zones")
@RestController
class UserZoneController {

    private final ZoneAdministrationService service;

    UserZoneController(ZoneAdministrationService service) {
        this.service= service;
    }

    @Operation(summary= "List the active zones, of one client or of all, with their area as GeoJSON")
    @GetMapping("/api/user/zones")
    List<Zone> zones(@RequestParam(required= false) String clientId) {
        return service.zones(clientId);
    }
}

package pt.ua.tqs.penedomove.route;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.hub.Location;

@Tag(name= "User: routes")
@RestController
class FastestRouteController {

    private final FastestRouteService service;

    FastestRouteController(FastestRouteService service) {
        this.service= service;
    }

    @Operation(summary= "Suggest the fastest routes for a vehicle to the hub closest to a destination")
    @GetMapping("/api/user/routes/fastest")
    List<SuggestedRoute> fastest(
            @RequestParam String vehicleCode,
            @RequestParam double lat,
            @RequestParam double lon,
            Authentication user) {
        return service.suggest(user.getName(), vehicleCode, new Location(lat, lon));
    }
}

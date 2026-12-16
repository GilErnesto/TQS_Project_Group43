package pt.ua.tqs.penedomove.route;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "User: routes")
@RestController
class ScenicRouteController {

    private final ScenicRouteService service;

    ScenicRouteController(ScenicRouteService service) {
        this.service= service;
    }

    @Operation(summary= "Suggest scenic routes for a vehicle, the ones with more to see first")
    @GetMapping("/api/user/routes/scenic")
    List<SuggestedRoute> scenic(@RequestParam String vehicleCode, Authentication user) {
        return service.suggest(user.getName(), vehicleCode);
    }
}

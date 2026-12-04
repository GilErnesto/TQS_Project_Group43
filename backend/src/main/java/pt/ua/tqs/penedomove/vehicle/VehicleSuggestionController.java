package pt.ua.tqs.penedomove.vehicle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nearest other hubs with available vehicles, for when a search at a hub comes back empty (US1.3). Takes the same
 * parameters as the search.
 */
@Tag(name= "User: vehicles")
@RestController
class VehicleSuggestionController {

    private final HubSuggestionService service;

    VehicleSuggestionController(HubSuggestionService service) {
        this.service= service;
    }

    @Operation(summary= "Suggest nearby hubs with available vehicles")
    @GetMapping("/api/user/vehicles/suggestions")
    List<HubAvailability> suggestions(
            @RequestParam(required= false) String hubCode,
            @RequestParam(required= false) VehicleType type,
            @RequestParam(required= false) Double lat,
            @RequestParam(required= false) Double lon,
            Authentication user) {
        return service.suggestions(user.getName(), VehicleSearch.of(hubCode, type, lat, lon));
    }
}

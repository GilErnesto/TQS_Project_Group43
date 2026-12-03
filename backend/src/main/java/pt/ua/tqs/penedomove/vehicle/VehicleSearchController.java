package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class VehicleSearchController {

    private final VehicleSearchService service;

    VehicleSearchController(VehicleSearchService service) {
        this.service= service;
    }

    @GetMapping("/api/user/vehicles/search")
    List<HubAvailability> search(
            @RequestParam(required= false) String hubCode,
            @RequestParam(required= false) VehicleType type,
            @RequestParam(required= false) Double lat,
            @RequestParam(required= false) Double lon,
            Authentication user) {
        return service.search(user.getName(), VehicleSearch.of(hubCode, type, lat, lon));
    }
}

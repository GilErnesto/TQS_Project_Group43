package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/vehicles")
class UserVehicleController {

    private final UserVehicleService service;

    UserVehicleController(UserVehicleService service) {
        this.service= service;
    }

    @GetMapping
    List<UserVehicleResponse> vehicles(@RequestParam String clientId, Authentication user) {
        return service.vehicles(user.getName(), clientId).stream().map(UserVehicleResponse::of).toList();
    }
}

package pt.ua.tqs.penedomove.vehicle;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/vehicles/{code}")
class VehicleOperationsController {

    private final VehicleOperationsService service;

    VehicleOperationsController(VehicleOperationsService service) {
        this.service= service;
    }

    @PostMapping("/state")
    RegisteredVehicle changeState(
            @PathVariable String code, @Valid @RequestBody StateChangeRequest request, Authentication admin) {
        return service.changeState(admin.getName(), code, request.state());
    }

    @PostMapping("/retire")
    RegisteredVehicle retire(@PathVariable String code, Authentication admin) {
        return service.retire(admin.getName(), code);
    }

    @PostMapping("/move")
    RegisteredVehicle move(@PathVariable String code, @Valid @RequestBody MoveRequest request, Authentication admin) {
        return service.move(admin.getName(), code, request.hubCode());
    }

    @GetMapping("/history")
    List<VehicleHistoryEntry> history(@PathVariable String code) {
        return service.history(code);
    }
}

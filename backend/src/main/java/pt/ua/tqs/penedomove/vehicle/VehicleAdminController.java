package pt.ua.tqs.penedomove.vehicle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: vehicles")
@RestController
@RequestMapping("/api/admin/vehicles")
class VehicleAdminController {

    private final VehicleRegistrationService service;

    VehicleAdminController(VehicleRegistrationService service) {
        this.service= service;
    }

    @Operation(summary= "Register a vehicle")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RegisteredVehicle register(@Valid @RequestBody NewVehicle vehicle) {
        return service.register(vehicle);
    }

    @Operation(summary= "Get a vehicle")
    @GetMapping("/{code}")
    RegisteredVehicle vehicle(@PathVariable String code) {
        return service.vehicle(code);
    }
}

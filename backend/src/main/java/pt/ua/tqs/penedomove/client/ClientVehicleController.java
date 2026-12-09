package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: vehicles")
@RestController
@RequestMapping("/api/client/vehicles")
class ClientVehicleController {

    private final ClientBackofficeService service;

    ClientVehicleController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "List the organisation's vehicles")
    @GetMapping
    List<VehicleResponse> vehicles(Authentication manager) {
        return service.vehicles(manager.getName()).stream().map(VehicleResponse::of).toList();
    }

    @Operation(summary= "Get one vehicle of the organisation")
    @GetMapping("/{id}")
    VehicleResponse vehicle(@PathVariable String id, Authentication manager) {
        var vehicle= service.vehicle(manager.getName(), id);
        return VehicleResponse.of(vehicle, service.position(vehicle.code()).orElse(null));
    }
}

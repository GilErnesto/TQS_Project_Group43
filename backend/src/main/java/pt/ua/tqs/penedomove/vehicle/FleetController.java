package pt.ua.tqs.penedomove.vehicle;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: fleet")
@RestController
class FleetController {

    private final FleetService service;

    FleetController(FleetService service) {
        this.service= service;
    }

    @Operation(summary= "List the whole fleet with filters")
    @GetMapping("/api/admin/vehicles")
    List<FleetVehicle> fleet(
            @RequestParam(required= false) List<VehicleState> state,
            @RequestParam(required= false) List<String> hubCode,
            @RequestParam(required= false) List<String> clientId,
            @RequestParam(required= false) List<VehicleType> type) {
        return service.fleet(FleetFilter.of(state, hubCode, clientId, type));
    }
}

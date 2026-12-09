package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Technician: maintenance map")
@RestController
class RepairMapController {

    private final RepairMapService map;

    RepairMapController(RepairMapService map) {
        this.map= map;
    }

    @Operation(summary= "List the vehicles in maintenance with their position, fault and open ticket")
    @GetMapping("/api/technician/vehicles/map")
    List<VehicleToRepair> vehicles() {
        return map.vehicles();
    }
}

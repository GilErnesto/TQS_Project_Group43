package pt.ua.tqs.penedomove.zone;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: zones")
@RestController
@RequestMapping("/api/admin/zones")
class ZoneController {

    private final ZoneAdministrationService service;

    ZoneController(ZoneAdministrationService service) {
        this.service= service;
    }

    @Operation(summary= "Create a restricted zone")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Zone create(@Valid @RequestBody NewZone zone) {
        return service.create(zone);
    }

    @Operation(summary= "List restricted zones")
    @GetMapping
    List<Zone> zones(@RequestParam(required= false) String clientId) {
        return service.zones(clientId);
    }

    @Operation(summary= "Remove a restricted zone")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String id) {
        service.remove(id);
    }
}

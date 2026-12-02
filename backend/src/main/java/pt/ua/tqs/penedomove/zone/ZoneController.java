package pt.ua.tqs.penedomove.zone;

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

@RestController
@RequestMapping("/api/admin/zones")
class ZoneController {

    private final ZoneAdministrationService service;

    ZoneController(ZoneAdministrationService service) {
        this.service= service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Zone create(@Valid @RequestBody NewZone zone) {
        return service.create(zone);
    }

    @GetMapping
    List<Zone> zones(@RequestParam(required= false) String clientId) {
        return service.zones(clientId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String id) {
        service.remove(id);
    }
}

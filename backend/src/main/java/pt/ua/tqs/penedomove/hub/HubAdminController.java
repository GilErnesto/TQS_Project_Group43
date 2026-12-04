package pt.ua.tqs.penedomove.hub;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: hubs")
@RestController
class HubAdminController {

    private final HubAdministrationService service;

    HubAdminController(HubAdministrationService service) {
        this.service= service;
    }

    @Operation(summary= "Create a hub")
    @PostMapping("/api/admin/hubs")
    @ResponseStatus(HttpStatus.CREATED)
    Hub create(@Valid @RequestBody NewHub hub, Authentication admin) {
        return service.create(admin.getName(), hub);
    }

    @Operation(summary= "List hubs")
    @GetMapping("/api/admin/hubs")
    List<Hub> hubs(@RequestParam(required= false) String clientId) {
        return service.hubs(clientId);
    }

    @Operation(summary= "Get a hub")
    @GetMapping("/api/admin/hubs/{code}")
    Hub hub(@PathVariable String code) {
        return service.hub(code);
    }

    @Operation(summary= "Update name, location and capacity of a hub")
    @PutMapping("/api/admin/hubs/{code}")
    Hub update(@PathVariable String code, @Valid @RequestBody HubUpdate update, Authentication admin) {
        return service.update(admin.getName(), code, update.terms());
    }

    @Operation(summary= "Remove a hub")
    @DeleteMapping("/api/admin/hubs/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String code, Authentication admin) {
        service.remove(admin.getName(), code);
    }

    @Operation(summary= "List the change log of hubs")
    @GetMapping("/api/admin/hub-changes")
    List<HubChange> changes(@RequestParam(required= false) String hubCode) {
        return service.changes(hubCode);
    }
}

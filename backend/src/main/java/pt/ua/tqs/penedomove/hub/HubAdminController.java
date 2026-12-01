package pt.ua.tqs.penedomove.hub;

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

@RestController
class HubAdminController {

    private final HubAdministrationService service;

    HubAdminController(HubAdministrationService service) {
        this.service= service;
    }

    @PostMapping("/api/admin/hubs")
    @ResponseStatus(HttpStatus.CREATED)
    Hub create(@Valid @RequestBody NewHub hub, Authentication admin) {
        return service.create(admin.getName(), hub);
    }

    @GetMapping("/api/admin/hubs")
    List<Hub> hubs(@RequestParam(required= false) String clientId) {
        return service.hubs(clientId);
    }

    @GetMapping("/api/admin/hubs/{code}")
    Hub hub(@PathVariable String code) {
        return service.hub(code);
    }

    @PutMapping("/api/admin/hubs/{code}")
    Hub update(@PathVariable String code, @Valid @RequestBody HubUpdate update, Authentication admin) {
        return service.update(admin.getName(), code, update.terms());
    }

    @DeleteMapping("/api/admin/hubs/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String code, Authentication admin) {
        service.remove(admin.getName(), code);
    }

    @GetMapping("/api/admin/hub-changes")
    List<HubChange> changes(@RequestParam(required= false) String hubCode) {
        return service.changes(hubCode);
    }
}

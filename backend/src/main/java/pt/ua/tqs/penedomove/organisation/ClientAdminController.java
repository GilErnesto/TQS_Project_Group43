package pt.ua.tqs.penedomove.organisation;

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
class ClientAdminController {

    private final ClientAdministrationService service;

    ClientAdminController(ClientAdministrationService service) {
        this.service= service;
    }

    @PostMapping("/api/admin/clients")
    @ResponseStatus(HttpStatus.CREATED)
    ClientDetails register(@Valid @RequestBody ClientRequest request, Authentication admin) {
        return service.register(admin.getName(), request.terms());
    }

    @GetMapping("/api/admin/clients")
    List<ClientDetails> clients() {
        return service.clients();
    }

    @GetMapping("/api/admin/clients/{id}")
    ClientDetails client(@PathVariable String id) {
        return service.client(id);
    }

    @PutMapping("/api/admin/clients/{id}")
    ClientDetails update(@PathVariable String id, @Valid @RequestBody ClientRequest request, Authentication admin) {
        return service.update(admin.getName(), id, request.terms());
    }

    @DeleteMapping("/api/admin/clients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String id, Authentication admin) {
        service.remove(admin.getName(), id);
    }

    @GetMapping("/api/admin/client-changes")
    List<ClientChange> changes(@RequestParam(required= false) String clientId) {
        return service.changes(clientId);
    }
}

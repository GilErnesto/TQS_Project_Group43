package pt.ua.tqs.penedomove.organisation;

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

@Tag(name= "Admin: clients")
@RestController
class ClientAdminController {

    private final ClientAdministrationService service;

    ClientAdminController(ClientAdministrationService service) {
        this.service= service;
    }

    @Operation(summary= "Create a client")
    @PostMapping("/api/admin/clients")
    @ResponseStatus(HttpStatus.CREATED)
    ClientDetails register(@Valid @RequestBody ClientRequest request, Authentication admin) {
        return service.register(admin.getName(), request.terms());
    }

    @Operation(summary= "List clients")
    @GetMapping("/api/admin/clients")
    List<ClientDetails> clients() {
        return service.clients();
    }

    @Operation(summary= "Get a client")
    @GetMapping("/api/admin/clients/{id}")
    ClientDetails client(@PathVariable String id) {
        return service.client(id);
    }

    @Operation(summary= "Replace the terms of a client")
    @PutMapping("/api/admin/clients/{id}")
    ClientDetails update(@PathVariable String id, @Valid @RequestBody ClientRequest request, Authentication admin) {
        return service.update(admin.getName(), id, request.terms());
    }

    @Operation(summary= "Remove a client")
    @DeleteMapping("/api/admin/clients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String id, Authentication admin) {
        service.remove(admin.getName(), id);
    }

    @Operation(summary= "List the change log of clients")
    @GetMapping("/api/admin/client-changes")
    List<ClientChange> changes(@RequestParam(required= false) String clientId) {
        return service.changes(clientId);
    }
}

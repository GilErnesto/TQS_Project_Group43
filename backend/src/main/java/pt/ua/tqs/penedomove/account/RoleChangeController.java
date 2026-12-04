package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: staff accounts")
@RestController
@RequestMapping("/api/admin")
class RoleChangeController {

    private final RoleChangeService service;

    RoleChangeController(RoleChangeService service) {
        this.service= service;
    }

    @Operation(summary= "Change the role of an account")
    @PutMapping("/accounts/{id}/role")
    AccountResponse changeRole(
            @PathVariable String id, @Valid @RequestBody RoleChangeRequest request, Authentication author) {
        return AccountResponse.of(service.changeRole(id, request.role(), author.getName()));
    }

    @Operation(summary= "List role changes")
    @GetMapping("/role-changes")
    List<RoleChange> roleChanges() {
        return service.changes();
    }
}

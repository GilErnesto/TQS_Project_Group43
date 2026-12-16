package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: staff accounts")
@RestController
@RequestMapping("/api/admin/accounts")
class AccountAdminController {

    private final AccountAdministrationService service;

    AccountAdminController(AccountAdministrationService service) {
        this.service= service;
    }

    @Operation(summary= "Create a client manager or technician account")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse create(@Valid @RequestBody StaffAccountRequest request) {
        return AccountResponse.of(
                service.createStaffAccount(request.name(), request.email(), request.role(), request.clientId()));
    }

    @Operation(summary= "List accounts by name, optionally of one role")
    @GetMapping
    List<AccountResponse> list(@RequestParam(required= false) Role role) {
        return service.accounts(role).stream().map(AccountResponse::of).toList();
    }

    @Operation(summary= "Deactivate an account")
    @PostMapping("/{id}/deactivate")
    AccountResponse deactivate(@PathVariable String id, Authentication admin) {
        return AccountResponse.of(service.deactivate(id, admin.getName()));
    }
}

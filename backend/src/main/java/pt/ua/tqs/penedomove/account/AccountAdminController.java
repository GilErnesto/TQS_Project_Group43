package pt.ua.tqs.penedomove.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/accounts")
class AccountAdminController {

    private final AccountAdministrationService service;

    AccountAdminController(AccountAdministrationService service) {
        this.service= service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse create(@Valid @RequestBody StaffAccountRequest request) {
        return AccountResponse.of(
                service.createStaffAccount(request.name(), request.email(), request.role(), request.clientId()));
    }

    @PostMapping("/{id}/deactivate")
    AccountResponse deactivate(@PathVariable String id, Authentication admin) {
        return AccountResponse.of(service.deactivate(id, admin.getName()));
    }
}

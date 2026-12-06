package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Registration")
@RestController
@RequestMapping("/api/accounts")
class AccountController {

    private final RegistrationService service;

    AccountController(RegistrationService service) {
        this.service= service;
    }

    @Operation(summary= "Register a new user account")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse register(@Valid @RequestBody RegistrationRequest request) {
        return AccountResponse.of(service.register(request.name(), request.email(), request.password(), request.residentOfClientId()));
    }
}

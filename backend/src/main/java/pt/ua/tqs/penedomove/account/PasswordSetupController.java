package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Authentication")
@RestController
@RequestMapping("/api/auth/password-setup")
class PasswordSetupController {

    private final PasswordSetupService service;

    PasswordSetupController(PasswordSetupService service) {
        this.service= service;
    }

    @Operation(summary= "Check a password setup token")
    @GetMapping("/{token}")
    PasswordSetupInfo info(@PathVariable String token) {
        return service.info(token);
    }

    @Operation(summary= "Set the password of an invited account")
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setPassword(@Valid @RequestBody PasswordSetupRequest request) {
        service.setPassword(request.token(), request.password());
    }
}

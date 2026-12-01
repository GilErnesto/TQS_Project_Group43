package pt.ua.tqs.penedomove.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-setup")
class PasswordSetupController {

    private final PasswordSetupService service;

    PasswordSetupController(PasswordSetupService service) {
        this.service= service;
    }

    @GetMapping("/{token}")
    PasswordSetupInfo info(@PathVariable String token) {
        return service.info(token);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setPassword(@Valid @RequestBody PasswordSetupRequest request) {
        service.setPassword(request.token(), request.password());
    }
}

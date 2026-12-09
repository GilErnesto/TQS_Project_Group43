package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: rules")
@RestController
@RequestMapping("/api/client/rules")
class ClientRulesController {

    private final ClientRulesService service;

    ClientRulesController(ClientRulesService service) {
        this.service= service;
    }

    @Operation(summary= "The organisation's current rules: maximum duration, overtime rate, no-show fee and rates")
    @GetMapping
    ClientRules rules(Authentication manager) {
        return service.rules(manager.getName());
    }

    @Operation(summary= "Replace the organisation's rules; new bookings and trips use them at once, the ones already "
            + "made keep their rules")
    @PutMapping
    ClientRules replace(@RequestBody ClientRulesRequest request, Authentication manager) {
        return service.replace(manager.getName(), request);
    }

    @ExceptionHandler(InvalidRulesException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidRulesException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }
}

package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "User: fault reports")
@RestController
@RequestMapping("/api/user/faults")
class UserFaultController {

    private final UserFaultService service;

    UserFaultController(UserFaultService service) {
        this.service= service;
    }

    @Operation(summary= "Report a fault of the vehicle of a trip I ended; opens its maintenance ticket")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MaintenanceTicket report(@RequestBody FaultReportRequest request, Authentication user) {
        return service.report(user.getName(), request);
    }
}

package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: revenue")
@RestController
class ClientRevenueController {

    private final ClientRevenueService service;

    ClientRevenueController(ClientRevenueService service) {
        this.service= service;
    }

    @Operation(summary= "The organisation's revenue in a month (yyyy-MM, this month by default): total charged, "
            + "PenedoMove's commission, the net amount and the charges not paid")
    @GetMapping("/api/client/revenue")
    ClientRevenue revenue(@RequestParam(required= false) String month, Authentication manager) {
        return service.monthOf(manager.getName(), month);
    }

    @ExceptionHandler(InvalidMonthException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidMonthException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }
}

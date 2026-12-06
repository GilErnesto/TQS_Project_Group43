package pt.ua.tqs.penedomove.maintenance;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A body that cannot be read (bad JSON, unknown severity) gets a fixed message that does not repeat the input. */
@RestControllerAdvice(assignableTypes= MaintenanceTicketController.class)
class MaintenanceTicketRequestHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadable() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "The request body is not valid."));
    }
}

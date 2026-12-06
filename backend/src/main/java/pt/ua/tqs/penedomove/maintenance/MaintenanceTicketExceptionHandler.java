package pt.ua.tqs.penedomove.maintenance;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Answers every refused ticket request with its status and {"message": ...}. Not limited to one controller: tickets
 * are also opened from the fault alerts, and these exceptions are only thrown by this package.
 */
@RestControllerAdvice
class MaintenanceTicketExceptionHandler {

    @ExceptionHandler(TicketException.class)
    ResponseEntity<Map<String, String>> refused(TicketException e) {
        return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
    }
}

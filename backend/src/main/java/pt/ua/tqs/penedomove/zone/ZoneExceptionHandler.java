package pt.ua.tqs.penedomove.zone;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= {ZoneController.class, ZoneAlertController.class})
class ZoneExceptionHandler {

    @ExceptionHandler(InvalidZoneException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidZoneException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler({ZoneNotFoundException.class, ZoneAlertNotFoundException.class})
    ResponseEntity<Map<String, String>> notFound(RuntimeException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ZoneAlertClosedException.class)
    ResponseEntity<Map<String, String>> conflict(ZoneAlertClosedException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}

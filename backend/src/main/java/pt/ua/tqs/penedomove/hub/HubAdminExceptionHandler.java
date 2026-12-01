package pt.ua.tqs.penedomove.hub;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= HubAdminController.class)
class HubAdminExceptionHandler {

    @ExceptionHandler(InvalidHubException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidHubException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(HubNotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(HubNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({HubCodeTakenException.class, HubInUseException.class, CapacityBelowVehiclesException.class})
    ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}

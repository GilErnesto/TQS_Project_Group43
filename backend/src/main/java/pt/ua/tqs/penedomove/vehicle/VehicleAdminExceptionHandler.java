package pt.ua.tqs.penedomove.vehicle;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= {VehicleAdminController.class, VehicleOperationsController.class})
class VehicleAdminExceptionHandler {

    @ExceptionHandler(InvalidVehicleException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidVehicleException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(VehicleNotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(VehicleNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({
        VehicleCodeTakenException.class, HubFullException.class, TransitionNotAllowedException.class,
        VehicleNotMovableException.class, VehicleUnderRepairException.class})
    ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= VehicleSearchController.class)
class VehicleSearchExceptionHandler {

    @ExceptionHandler(InvalidSearchException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidSearchException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }
}

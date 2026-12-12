package pt.ua.tqs.penedomove.payment;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= {ChargeController.class, AdminChargeController.class})
class ChargeExceptionHandler {

    @ExceptionHandler(ChargeException.class)
    ResponseEntity<Map<String, String>> charge(ChargeException e) {
        return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
    }
}

package pt.ua.tqs.penedomove.payment;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Every answer has a fixed message; none of them, nor the logs, repeat what the user sent. */
@RestControllerAdvice(assignableTypes= PaymentMethodController.class)
class PaymentMethodExceptionHandler {

    @ExceptionHandler(InvalidPaymentMethodException.class)
    ResponseEntity<Map<String, String>> invalid(InvalidPaymentMethodException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }

    /**
     * Handled here so that Spring's default resolver does not log the parser's message at WARN: it may contain a
     * value from the body.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadable() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "The request body is not valid JSON."));
    }

    @ExceptionHandler(PaymentMethodRefusedException.class)
    ResponseEntity<Map<String, String>> refused(PaymentMethodRefusedException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(PaymentMethodConflictException.class)
    ResponseEntity<Map<String, String>> conflict(PaymentMethodConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(PaymentMethodNotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(PaymentMethodNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
    }
}

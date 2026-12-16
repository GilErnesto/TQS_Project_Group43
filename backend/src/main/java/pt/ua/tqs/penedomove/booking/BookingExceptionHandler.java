package pt.ua.tqs.penedomove.booking;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Answers every refused booking or trip request with its status and {"message": ...}. */
@RestControllerAdvice(basePackageClasses= BookingExceptionHandler.class)
class BookingExceptionHandler {

    @ExceptionHandler(BookingException.class)
    ResponseEntity<Map<String, String>> refused(BookingException e) {
        return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
    }

    /** A body that cannot be read gets a fixed message that does not repeat the input. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadable() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "The request body is not valid."));
    }
}

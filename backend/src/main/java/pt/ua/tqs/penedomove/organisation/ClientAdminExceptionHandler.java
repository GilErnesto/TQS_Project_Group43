package pt.ua.tqs.penedomove.organisation;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes= ClientAdminController.class)
class ClientAdminExceptionHandler {

    @ExceptionHandler(ClientNotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(ClientNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ClientNameTakenException.class, ClientInUseException.class})
    ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}

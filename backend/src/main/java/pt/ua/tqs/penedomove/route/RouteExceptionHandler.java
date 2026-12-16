package pt.ua.tqs.penedomove.route;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Answers every refused request for routes with its status and {"message": ...}. */
@RestControllerAdvice(basePackageClasses= RouteExceptionHandler.class)
class RouteExceptionHandler {

    @ExceptionHandler(RouteException.class)
    ResponseEntity<Map<String, String>> refused(RouteException e) {
        return ResponseEntity.status(e.status()).body(Map.of("message", e.getMessage()));
    }
}

package pt.ua.tqs.penedomove.alert;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
class AlertNotFoundException extends RuntimeException {

    AlertNotFoundException(String id) {
        super("Alert not found: " + id);
    }
}

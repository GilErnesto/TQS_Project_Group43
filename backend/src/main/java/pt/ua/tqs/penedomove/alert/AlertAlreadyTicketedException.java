package pt.ua.tqs.penedomove.alert;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class AlertAlreadyTicketedException extends RuntimeException {

    AlertAlreadyTicketedException(String id) {
        super("Alert already has a ticket: " + id);
    }
}

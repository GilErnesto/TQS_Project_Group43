package pt.ua.tqs.penedomove.alert;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_IMPLEMENTED)
class TicketingUnavailableException extends RuntimeException {

    TicketingUnavailableException() {
        super("No ticket system is available");
    }
}

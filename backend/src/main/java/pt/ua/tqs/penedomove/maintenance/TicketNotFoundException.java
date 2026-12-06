package pt.ua.tqs.penedomove.maintenance;

import org.springframework.http.HttpStatus;

class TicketNotFoundException extends TicketException {

    TicketNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}

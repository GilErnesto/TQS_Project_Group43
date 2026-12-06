package pt.ua.tqs.penedomove.maintenance;

import org.springframework.http.HttpStatus;

class TicketConflictException extends TicketException {

    TicketConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}

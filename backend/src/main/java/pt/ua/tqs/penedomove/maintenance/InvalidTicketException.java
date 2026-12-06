package pt.ua.tqs.penedomove.maintenance;

import org.springframework.http.HttpStatus;

class InvalidTicketException extends TicketException {

    InvalidTicketException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}

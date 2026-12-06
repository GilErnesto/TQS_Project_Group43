package pt.ua.tqs.penedomove.maintenance;

import org.springframework.http.HttpStatus;

/** A ticket request that cannot be carried out; the status and message are sent back as they are. */
public abstract class TicketException extends RuntimeException {

    private final HttpStatus status;

    TicketException(HttpStatus status, String message) {
        super(message);
        this.status= status;
    }

    public HttpStatus status() {
        return status;
    }
}

package pt.ua.tqs.penedomove.booking;

import org.springframework.http.HttpStatus;

/** A booking or trip request that cannot be carried out; the status and message are sent back as they are. */
public class BookingException extends RuntimeException {

    private final HttpStatus status;

    private BookingException(HttpStatus status, String message) {
        super(message);
        this.status= status;
    }

    static BookingException invalid(String message) {
        return new BookingException(HttpStatus.BAD_REQUEST, message);
    }

    static BookingException notFound(String message) {
        return new BookingException(HttpStatus.NOT_FOUND, message);
    }

    static BookingException conflict(String message) {
        return new BookingException(HttpStatus.CONFLICT, message);
    }

    public HttpStatus status() {
        return status;
    }
}

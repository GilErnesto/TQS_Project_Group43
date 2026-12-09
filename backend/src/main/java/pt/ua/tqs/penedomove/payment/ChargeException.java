package pt.ua.tqs.penedomove.payment;

import org.springframework.http.HttpStatus;

public class ChargeException extends RuntimeException {

    private final HttpStatus status;

    private ChargeException(HttpStatus status, String message) {
        super(message);
        this.status= status;
    }

    static ChargeException notFound(String message) {
        return new ChargeException(HttpStatus.NOT_FOUND, message);
    }

    static ChargeException conflict(String message) {
        return new ChargeException(HttpStatus.CONFLICT, message);
    }

    static ChargeException refused(String message) {
        return new ChargeException(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }

    public HttpStatus status() {
        return status;
    }
}

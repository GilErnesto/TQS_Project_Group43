package pt.ua.tqs.penedomove.route;

import org.springframework.http.HttpStatus;

/** A request for routes that cannot be answered; the status and message are sent back as they are. */
class RouteException extends RuntimeException {

    private final HttpStatus status;

    private RouteException(HttpStatus status, String message) {
        super(message);
        this.status= status;
    }

    static RouteException invalid(String message) {
        return new RouteException(HttpStatus.BAD_REQUEST, message);
    }

    static RouteException notFound(String message) {
        return new RouteException(HttpStatus.NOT_FOUND, message);
    }

    static RouteException conflict(String message) {
        return new RouteException(HttpStatus.CONFLICT, message);
    }

    HttpStatus status() {
        return status;
    }
}

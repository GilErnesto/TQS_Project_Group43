package pt.ua.tqs.penedomove.client;

class InvalidMonthException extends RuntimeException {

    InvalidMonthException() {
        super("The month must be written as YYYY-MM.");
    }
}

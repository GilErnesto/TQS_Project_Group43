package pt.ua.tqs.penedomove.vehicle;

class UnknownHubException extends RuntimeException {

    UnknownHubException() {
        super("Hub not found");
    }
}

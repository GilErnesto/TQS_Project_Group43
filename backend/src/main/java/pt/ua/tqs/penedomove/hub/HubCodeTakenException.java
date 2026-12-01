package pt.ua.tqs.penedomove.hub;

class HubCodeTakenException extends RuntimeException {

    HubCodeTakenException() {
        super("A hub with this code already exists");
    }
}

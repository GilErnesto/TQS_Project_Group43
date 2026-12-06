package pt.ua.tqs.penedomove.vehicle;

class HubFullException extends RuntimeException {

    HubFullException() {
        super("The hub has no free space");
    }
}

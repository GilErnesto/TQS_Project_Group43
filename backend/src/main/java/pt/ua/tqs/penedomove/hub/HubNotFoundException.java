package pt.ua.tqs.penedomove.hub;

class HubNotFoundException extends RuntimeException {

    HubNotFoundException() {
        super("Hub not found");
    }
}

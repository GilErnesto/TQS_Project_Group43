package pt.ua.tqs.penedomove.hub;

class HubInUseException extends RuntimeException {

    HubInUseException() {
        super("The hub still has vehicles or active bookings");
    }
}

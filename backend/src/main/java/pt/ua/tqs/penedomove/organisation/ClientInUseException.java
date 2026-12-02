package pt.ua.tqs.penedomove.organisation;

class ClientInUseException extends RuntimeException {

    ClientInUseException() {
        super("The client still has hubs, vehicles or active bookings");
    }
}

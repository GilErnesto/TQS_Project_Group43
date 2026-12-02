package pt.ua.tqs.penedomove.organisation;

class ClientNotFoundException extends RuntimeException {

    ClientNotFoundException() {
        super("Client not found");
    }
}

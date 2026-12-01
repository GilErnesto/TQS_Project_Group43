package pt.ua.tqs.penedomove.organisation;

class ClientNameTakenException extends RuntimeException {

    ClientNameTakenException() {
        super("A client with this name already exists");
    }
}

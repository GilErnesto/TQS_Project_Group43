package pt.ua.tqs.penedomove.resident;

public class ResidentRequestExistsException extends RuntimeException {

    public ResidentRequestExistsException(String clientId) {
        super("A resident request for client " + clientId + " is already pending or approved");
    }
}

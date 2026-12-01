package pt.ua.tqs.penedomove.resident;

public class UnknownClientException extends RuntimeException {

    public UnknownClientException(String clientId) {
        super("Unknown client: " + clientId);
    }
}

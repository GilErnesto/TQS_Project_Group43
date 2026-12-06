package pt.ua.tqs.penedomove.organisation;

import java.util.List;

public interface ClientChangeRepository {

    void add(ClientChange change);

    List<ClientChange> list(String clientId);
}

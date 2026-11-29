package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import java.util.Optional;

public interface ClientRepository {

    Optional<Client> findById(String id);

    List<Client> findAll();

    void save(Client client);
}

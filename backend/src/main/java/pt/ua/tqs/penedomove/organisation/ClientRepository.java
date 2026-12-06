package pt.ua.tqs.penedomove.organisation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ClientRepository {

    Optional<Client> findById(String id);

    List<Client> findAll();

    void add(Client client);

    Optional<ClientDetails> findDetails(String id);

    List<ClientDetails> findAllDetails();

    void register(ClientDetails client);

    void replace(ClientDetails client);

    void markRemoved(String id, Instant at);

    boolean nameTaken(String name, String exceptId);

    boolean inUse(String id);
}

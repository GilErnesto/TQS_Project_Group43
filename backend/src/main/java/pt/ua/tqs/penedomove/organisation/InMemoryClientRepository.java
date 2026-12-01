package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class InMemoryClientRepository implements ClientRepository {

    private final Map<String, Client> clients= new ConcurrentHashMap<>();

    InMemoryClientRepository(@Value("${penedomove.clients.seed:}") List<String> seed) {
        for (var entry : seed) {
            var separator= entry.indexOf(':');
            if (separator < 1) {
                throw new IllegalArgumentException("Invalid client seed entry: " + entry);
            }
            var client= new Client(entry.substring(0, separator).trim(), entry.substring(separator + 1).trim());
            clients.put(client.id(), client);
        }
    }

    @Override
    public Optional<Client> findById(String id) {
        return Optional.ofNullable(clients.get(id));
    }

    @Override
    public List<Client> findAll() {
        return List.copyOf(clients.values());
    }

    @Override
    public void save(Client client) {
        clients.put(client.id(), client);
    }
}

package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
class JpaClientRepository implements ClientRepository {

    private final ClientJpaRepository clients;

    JpaClientRepository(ClientJpaRepository clients) {
        this.clients= clients;
    }

    @Override
    public Optional<Client> findById(String id) {
        return Uuids.parse(id).flatMap(clients::findById).map(ClientEntity::toDomain);
    }

    @Override
    public List<Client> findAll() {
        return clients.findAllByOrderByName().stream().map(ClientEntity::toDomain).toList();
    }

    @Override
    public void save(Client client) {
        clients.saveAndFlush(ClientEntity.of(client));
    }
}

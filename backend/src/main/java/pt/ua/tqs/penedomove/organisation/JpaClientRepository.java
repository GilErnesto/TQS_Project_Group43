package pt.ua.tqs.penedomove.organisation;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaClientRepository implements ClientRepository {

    private final ClientJpaRepository clients;
    private final EntityManager entityManager;

    JpaClientRepository(ClientJpaRepository clients, EntityManager entityManager) {
        this.clients= clients;
        this.entityManager= entityManager;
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
    @Transactional
    public void add(Client client) {
        entityManager.persist(ClientEntity.of(client));
        entityManager.flush();
    }
}

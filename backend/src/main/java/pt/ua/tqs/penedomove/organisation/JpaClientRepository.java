package pt.ua.tqs.penedomove.organisation;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaClientRepository implements ClientRepository {

    private static final UUID NO_CLIENT= new UUID(0, 0);

    private final ClientJpaRepository clients;
    private final EntityManager entityManager;

    JpaClientRepository(ClientJpaRepository clients, EntityManager entityManager) {
        this.clients= clients;
        this.entityManager= entityManager;
    }

    @Override
    public Optional<Client> findById(String id) {
        return active(id).map(ClientEntity::toDomain);
    }

    @Override
    public List<Client> findAll() {
        return clients.findAllByRemovedAtIsNullOrderByName().stream().map(ClientEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public void add(Client client) {
        entityManager.persist(ClientEntity.of(client));
        entityManager.flush();
    }

    @Override
    public Optional<ClientDetails> findDetails(String id) {
        return active(id).map(ClientEntity::toDetails);
    }

    @Override
    public List<ClientDetails> findAllDetails() {
        return clients.findAllByRemovedAtIsNullOrderByName().stream().map(ClientEntity::toDetails).toList();
    }

    @Override
    @Transactional
    public void register(ClientDetails client) {
        entityManager.persist(ClientEntity.of(client));
        entityManager.flush();
    }

    @Override
    @Transactional
    public void replace(ClientDetails client) {
        var managed= entityManager.merge(ClientEntity.of(client));
        entityManager.flush();
        entityManager.detach(managed);
    }

    @Override
    @Transactional
    public void markRemoved(String id, Instant at) {
        active(id).ifPresent(client -> {
            client.markRemoved(at);
            entityManager.flush();
        });
    }

    @Override
    public boolean nameTaken(String name, String exceptId) {
        return clients.nameTaken(name, Uuids.parse(exceptId).orElse(NO_CLIENT));
    }

    @Override
    public boolean inUse(String id) {
        return Uuids.parse(id).map(clients::inUse).orElse(false);
    }

    private Optional<ClientEntity> active(String id) {
        return Uuids.parse(id).flatMap(clients::findByIdAndRemovedAtIsNull);
    }
}

package pt.ua.tqs.penedomove.resident;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaResidentRequestRepository implements ResidentRequestRepository {

    private final ResidentRequestJpaRepository requests;
    private final EntityManager entityManager;

    JpaResidentRequestRepository(ResidentRequestJpaRepository requests, EntityManager entityManager) {
        this.requests= requests;
        this.entityManager= entityManager;
    }

    @Override
    public Optional<ResidentRequest> findById(String id) {
        return Uuids.parse(id).flatMap(requests::findById).map(ResidentRequestEntity::toDomain);
    }

    @Override
    public List<ResidentRequest> findByAccountId(String accountId) {
        return Uuids.parse(accountId)
                .map(uuid -> requests.findByAccountIdOrderByRequestedAt(uuid).stream().map(ResidentRequestEntity::toDomain).toList())
                .orElse(List.of());
    }

    @Override
    public List<ResidentRequest> findByClientId(String clientId) {
        return Uuids.parse(clientId)
                .map(uuid -> requests.findByClientIdOrderByRequestedAt(uuid).stream().map(ResidentRequestEntity::toDomain).toList())
                .orElse(List.of());
    }

    @Override
    @Transactional
    public void add(ResidentRequest request) {
        entityManager.persist(ResidentRequestEntity.of(request));
        entityManager.flush();
    }

    @Override
    @Transactional
    public void replace(ResidentRequest request) {
        requests.saveAndFlush(ResidentRequestEntity.of(request));
    }
}

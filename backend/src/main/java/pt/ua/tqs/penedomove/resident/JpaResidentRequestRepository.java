package pt.ua.tqs.penedomove.resident;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
class JpaResidentRequestRepository implements ResidentRequestRepository {

    private final ResidentRequestJpaRepository requests;

    JpaResidentRequestRepository(ResidentRequestJpaRepository requests) {
        this.requests= requests;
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
    public void save(ResidentRequest request) {
        requests.saveAndFlush(ResidentRequestEntity.of(request));
    }
}

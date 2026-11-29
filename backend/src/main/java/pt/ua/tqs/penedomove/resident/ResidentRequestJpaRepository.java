package pt.ua.tqs.penedomove.resident;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ResidentRequestJpaRepository extends JpaRepository<ResidentRequestEntity, UUID> {

    List<ResidentRequestEntity> findByAccountIdOrderByRequestedAt(UUID accountId);

    List<ResidentRequestEntity> findByClientIdOrderByRequestedAt(UUID clientId);
}

package pt.ua.tqs.penedomove.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AccountJpaRepository extends JpaRepository<AccountEntity, UUID> {

    Optional<AccountEntity> findByEmail(String email);

    List<AccountEntity> findByClientIdOrderByEmail(UUID clientId);

    boolean existsByEmail(String email);

    List<AccountEntity> findAllByOrderByNameAscEmailAsc();
}

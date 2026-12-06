package pt.ua.tqs.penedomove.account;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface RoleChangeJpaRepository extends JpaRepository<RoleChangeEntity, UUID> {

    List<RoleChangeEntity> findAllByOrderByChangedAtAsc();
}

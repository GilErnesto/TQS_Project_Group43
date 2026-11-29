package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ClientJpaRepository extends JpaRepository<ClientEntity, UUID> {

    List<ClientEntity> findAllByOrderByName();
}

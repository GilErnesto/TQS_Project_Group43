package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ClientJpaRepository extends JpaRepository<ClientEntity, UUID> {

    Optional<ClientEntity> findByIdAndRemovedAtIsNull(UUID id);

    List<ClientEntity> findAllByRemovedAtIsNullOrderByName();

    @Query(value= """
            SELECT EXISTS (
                SELECT 1 FROM client
                WHERE lower(name) = lower(:name) AND removed_at IS NULL AND id <> :exceptId)""", nativeQuery= true)
    boolean nameTaken(@Param("name") String name, @Param("exceptId") UUID exceptId);

    @Query(value= """
            SELECT EXISTS (SELECT 1 FROM hub WHERE client_id = :id AND removed_at IS NULL)
                OR EXISTS (SELECT 1 FROM vehicle WHERE client_id = :id AND state <> 'RETIRED')
                OR EXISTS (
                    SELECT 1 FROM booking b
                    JOIN vehicle v ON v.id = b.vehicle_id
                    JOIN hub h ON h.id = b.hub_id
                    WHERE b.status = 'ACTIVE' AND (v.client_id = :id OR h.client_id = :id))""", nativeQuery= true)
    boolean inUse(@Param("id") UUID id);
}

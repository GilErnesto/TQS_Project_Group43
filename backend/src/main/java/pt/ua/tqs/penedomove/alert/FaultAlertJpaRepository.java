package pt.ua.tqs.penedomove.alert;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface FaultAlertJpaRepository extends JpaRepository<FaultAlertEntity, UUID> {

    List<FaultAlertEntity> findByStatus(AlertStatus status);

    @Query(nativeQuery= true, value= "SELECT id FROM vehicle WHERE code = :code")
    Optional<UUID> vehicleIdByCode(String code);

    @Query(nativeQuery= true, value= "SELECT id FROM hub WHERE code = :code")
    Optional<UUID> hubIdByCode(String code);

    @Query(nativeQuery= true, value= "SELECT CAST(id AS text), code FROM vehicle WHERE id IN (:ids)")
    List<Object[]> vehicleCodes(Collection<UUID> ids);

    @Query(nativeQuery= true, value= "SELECT CAST(id AS text), code FROM hub WHERE id IN (:ids)")
    List<Object[]> hubCodes(Collection<UUID> ids);
}

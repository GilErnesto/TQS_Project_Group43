package pt.ua.tqs.penedomove.alert;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface FaultAlertJpaRepository extends JpaRepository<FaultAlertEntity, UUID> {

    List<FaultAlertEntity> findByStatus(AlertStatus status);

    @Query(nativeQuery= true, value= "SELECT id FROM vehicle WHERE code = :code")
    Optional<UUID> vehicleIdByCode(String code);

    @Query(nativeQuery= true, value= "SELECT code FROM vehicle WHERE id = :id")
    String vehicleCodeById(UUID id);

    @Query(nativeQuery= true, value= "SELECT id FROM hub WHERE code = :code")
    Optional<UUID> hubIdByCode(String code);

    @Query(nativeQuery= true, value= "SELECT code FROM hub WHERE id = :id")
    String hubCodeById(UUID id);
}

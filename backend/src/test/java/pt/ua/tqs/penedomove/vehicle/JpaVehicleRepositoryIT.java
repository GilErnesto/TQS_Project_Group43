package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.OTHER_DEMO_CLIENT;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JpaVehicleRepositoryIT {

    @Autowired
    private VehicleRepository repository;

    @Autowired
    private VehiclePermissionRepository permissions;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void seededSimulatorVehiclesBelongToTheDemoClient() {
        assertThat(repository.findById("EB-001")).hasValueSatisfying(vehicle -> {
            assertThat(vehicle.clientId()).isEqualTo(DEMO_CLIENT);
            assertThat(vehicle.type()).isEqualTo(VehicleType.E_BIKE);
        });
        assertThat(repository.findById("EB-050")).isPresent();
        assertThat(repository.findById("EB-051")).isEmpty();
    }

    @Test
    void newVehicleIsCreatedAndSavingAgainUpdatesIt() {
        var created= new Vehicle("REPO-1", VehicleState.AVAILABLE, 90, null, OTHER_DEMO_CLIENT, VehicleType.E_SCOOTER);
        repository.save(created);
        var updated= new Vehicle("REPO-1", VehicleState.MAINTENANCE, 40, Instant.parse("2026-11-29T10:00:00Z"),
                OTHER_DEMO_CLIENT, VehicleType.E_SCOOTER);

        repository.save(updated);

        assertThat(repository.findById("REPO-1")).contains(updated);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsVehicles() {
        var other= new Vehicle("REPO-2", VehicleState.AVAILABLE, 90, null, OTHER_DEMO_CLIENT, VehicleType.E_BIKE);
        repository.save(other);

        assertThat(repository.findByClientId(OTHER_DEMO_CLIENT)).contains(other)
                .allSatisfy(vehicle -> assertThat(vehicle.clientId()).isEqualTo(OTHER_DEMO_CLIENT));
        assertThat(repository.findByClientId("not-a-uuid")).isEmpty();
    }

    @Test
    void permittedTypesComeFromTheClientsCurrentRules() {
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Rules Client");
        fixtures.permissions(client, "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:RESIDENT");

        assertThat(permissions.permittedTypes(client, UserProfile.TOURIST)).containsExactly(VehicleType.E_BIKE);
        assertThat(permissions.permittedTypes(client, UserProfile.RESIDENT))
                .containsExactlyInAnyOrder(VehicleType.E_BIKE, VehicleType.E_SCOOTER);
        assertThat(permissions.permittedTypes(DEMO_CLIENT, UserProfile.TOURIST))
                .containsExactlyInAnyOrder(VehicleType.E_BIKE, VehicleType.E_SCOOTER);
        assertThat(permissions.permittedTypes(fixtures.client("No Rules"), UserProfile.RESIDENT)).isEmpty();
    }
}

package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry.HubSlot;

@SpringBootTest
@Transactional
class JdbcVehicleRegistryIT {

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Registry Org");
        hub= fixtures.hub(client, 3);
    }

    private RegisteredVehicle newVehicle(String code) {
        return new RegisteredVehicle(code, VehicleType.E_SCOOTER, "Xiaomi 4 Pro", client, hub, VehicleState.UNAVAILABLE, 0, null);
    }

    @Test
    void registeredVehicleKeepsItsModelClientAndHub() {
        var vehicle= newVehicle("RG-001");

        registry.register(vehicle);

        assertThat(registry.find("RG-001")).contains(vehicle);
        assertThat(vehicles.findById("RG-001")).contains(
                new Vehicle("RG-001", VehicleState.UNAVAILABLE, 0, null, client, VehicleType.E_SCOOTER));
    }

    @Test
    void unknownVehicleIsNotFound() {
        assertThat(registry.find("NOPE-1")).isEmpty();
    }

    @Test
    void codeIsTakenOnceRegistered() {
        assertThat(registry.codeTaken("RG-002")).isFalse();

        registry.register(newVehicle("RG-002"));

        assertThat(registry.codeTaken("RG-002")).isTrue();
        assertThatThrownBy(() -> registry.register(newVehicle("RG-002"))).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void hubSlotCountsTheVehiclesThatAreNotRetired() {
        fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        fixtures.vehicle(client, hub, "E_BIKE", "RETIRED");

        assertThat(registry.lockHub(hub)).contains(new HubSlot(hub, client, 3, 2));
    }

    @Test
    void unknownHubHasNoSlot() {
        assertThat(registry.lockHub("NO-HUB")).isEmpty();
    }

    @Test
    void removedHubHasNoSlot() {
        fixtures.removeHub(hub, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(registry.lockHub(hub)).isEmpty();
    }
}

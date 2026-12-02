package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class VehicleOperationsRepositoryIT {

    private static final Instant AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String bike;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Operations Org");
        hub= fixtures.hub(client, 5);
        bike= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
    }

    private long version() {
        return jdbc.sql("SELECT version FROM vehicle WHERE code = ?").param(bike).query(Long.class).single();
    }

    @Test
    void lockReadsTheVehicle() {
        assertThat(registry.lock(bike)).hasValueSatisfying(vehicle -> {
            assertThat(vehicle.state()).isEqualTo(VehicleState.AVAILABLE);
            assertThat(vehicle.hubCode()).isEqualTo(hub);
        });
        assertThat(registry.lock("NOPE-1")).isEmpty();
    }

    @Test
    void retiringStoresTheStateAndTheTimeAndBumpsTheVersion() {
        var before= version();

        registry.changeState(bike, VehicleState.RETIRED, AT);

        assertThat(vehicles.findById(bike)).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.RETIRED));
        assertThat(jdbc.sql("SELECT retired_at FROM vehicle WHERE code = ?").param(bike).query(OffsetDateTime.class).single().toInstant())
                .isEqualTo(AT);
        assertThat(version()).isEqualTo(before + 1);
    }

    @Test
    void otherStatesLeaveTheRetirementTimeEmpty() {
        registry.changeState(bike, VehicleState.MAINTENANCE, AT);

        assertThat(registry.find(bike)).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.MAINTENANCE));
        assertThat(jdbc.sql("SELECT retired_at FROM vehicle WHERE code = ?").param(bike).query(OffsetDateTime.class).optional())
                .isEmpty();
    }

    @Test
    void movingChangesTheHubAndTheClientAndBumpsTheVersion() {
        var other= fixtures.client("Other Operations Org");
        var otherHub= fixtures.hub(other, 5);
        var before= version();

        registry.moveTo(bike, otherHub, other);

        assertThat(registry.find(bike)).hasValueSatisfying(v -> {
            assertThat(v.hubCode()).isEqualTo(otherHub);
            assertThat(v.clientId()).isEqualTo(other);
        });
        assertThat(version()).isEqualTo(before + 1);
    }

    @Test
    void historyListsTelemetryAndManualChangesNewestFirst() {
        vehicles.recordTelemetryStateChange(bike, VehicleState.AVAILABLE, VehicleState.UNAVAILABLE, hub, AT);
        registry.recordManualChange(bike, VehicleState.UNAVAILABLE, VehicleState.MAINTENANCE, hub, "admin", AT.plusSeconds(60));

        assertThat(registry.history(bike)).containsExactly(
                new VehicleHistoryEntry(VehicleState.UNAVAILABLE, VehicleState.MAINTENANCE, hub, StateChangeCause.MANUAL,
                        "admin", AT.plusSeconds(60)),
                new VehicleHistoryEntry(VehicleState.AVAILABLE, VehicleState.UNAVAILABLE, hub, StateChangeCause.TELEMETRY,
                        null, AT));
    }
}

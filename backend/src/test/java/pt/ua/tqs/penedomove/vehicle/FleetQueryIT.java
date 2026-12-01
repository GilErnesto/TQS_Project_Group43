package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class FleetQueryIT {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String other;
    private String centre;
    private String beach;
    private String bike;
    private String scooter;
    private String otherBike;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Fleet Query Org");
        other= fixtures.client("Other Fleet Query Org");
        centre= fixtures.hub(client, 10);
        beach= fixtures.hub(client, 10);
        bike= fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        scooter= fixtures.vehicle(client, beach, "E_SCOOTER", "MAINTENANCE");
        otherBike= fixtures.vehicle(other, fixtures.hub(other, 10), "E_BIKE", "UNAVAILABLE");
        fixtures.lastReading(bike, READ_AT);
    }

    private static FleetFilter clients(String... ids) {
        return new FleetFilter(Set.of(), Set.of(), Set.of(ids), Set.of());
    }

    @Test
    void eachRowShowsStateBatteryHubClientAndLastReading() {
        assertThat(registry.fleet(clients(client))).contains(new FleetRow(
                bike, VehicleType.E_BIKE, null, VehicleState.AVAILABLE, 100, centre, client, "Fleet Query Org", READ_AT));
    }

    @Test
    void withoutFiltersEveryVehicleIsListedByCode() {
        var codes= registry.fleet(FleetFilter.none()).stream().map(FleetRow::code).toList();

        assertThat(codes).contains(bike, scooter, otherBike, "EB-001").isSorted();
    }

    @Test
    void filtersByOneOrMoreClients() {
        assertThat(registry.fleet(clients(client))).extracting(FleetRow::code).containsExactlyInAnyOrder(bike, scooter);
        assertThat(registry.fleet(clients(client, other))).extracting(FleetRow::code)
                .containsExactlyInAnyOrder(bike, scooter, otherBike);
    }

    @Test
    void filtersByStateHubAndTypeTogether() {
        var maintenanceScootersAtTheBeach= new FleetFilter(
                Set.of(VehicleState.MAINTENANCE, VehicleState.UNAVAILABLE), Set.of(beach), Set.of(), Set.of(VehicleType.E_SCOOTER));

        assertThat(registry.fleet(maintenanceScootersAtTheBeach)).extracting(FleetRow::code).containsExactly(scooter);
    }

    @Test
    void hubCodeFilterIgnoresCase() {
        var filter= new FleetFilter(Set.of(), Set.of(centre.toLowerCase()), Set.of(), Set.of());

        assertThat(registry.fleet(filter)).extracting(FleetRow::code).containsExactly(bike);
    }

    @Test
    void malformedClientIdMatchesNothing() {
        assertThat(registry.fleet(clients("not-a-uuid"))).isEmpty();
    }
}

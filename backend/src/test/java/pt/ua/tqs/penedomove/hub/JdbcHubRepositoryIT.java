package pt.ua.tqs.penedomove.hub;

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

@SpringBootTest
@Transactional
class JdbcHubRepositoryIT {

    private static final HubTerms CENTRE= new HubTerms("Centro", new Location(40.6405, -8.6538), 4);
    private static final Instant REMOVED_AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private HubRepository hubs;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Hub Repo Org");
    }

    @Test
    void addedHubKeepsItsNameLocationCapacityAndClient() {
        hubs.add("HR-001", client, CENTRE);

        assertThat(hubs.find("HR-001")).contains(new Hub("HR-001", client, "Centro", new Location(40.6405, -8.6538), 4, 0));
    }

    @Test
    void hubCountsTheVehiclesThatAreNotRetired() {
        hubs.add("HR-002", client, CENTRE);
        fixtures.vehicle(client, "HR-002", "E_BIKE", "AVAILABLE");
        fixtures.vehicle(client, "HR-002", "E_BIKE", "MAINTENANCE");
        fixtures.vehicle(client, "HR-002", "E_BIKE", "RETIRED");

        assertThat(hubs.find("HR-002")).hasValueSatisfying(hub -> assertThat(hub.vehicles()).isEqualTo(2));
        assertThat(hubs.lock("HR-002")).hasValueSatisfying(hub -> assertThat(hub.vehicles()).isEqualTo(2));
    }

    @Test
    void listsActiveHubsByCodeOptionallyOfOneClient() {
        var other= fixtures.client("Other Hub Repo Org");
        hubs.add("HR-012", client, CENTRE);
        hubs.add("HR-011", client, CENTRE);
        hubs.add("HR-013", other, CENTRE);
        hubs.add("HR-014", client, CENTRE);
        hubs.markRemoved("HR-014", REMOVED_AT);

        assertThat(hubs.findAll(client)).extracting(Hub::code).containsExactly("HR-011", "HR-012");
        assertThat(hubs.findAll(null)).extracting(Hub::code).contains("HR-011", "HR-012", "HR-013", "HUB-01")
                .doesNotContain("HR-014");
    }

    @Test
    void updateChangesNameLocationAndCapacity() {
        hubs.add("HR-003", client, CENTRE);

        hubs.update("HR-003", new HubTerms("Praia", new Location(40.64, -8.75), 9));

        assertThat(hubs.find("HR-003")).contains(new Hub("HR-003", client, "Praia", new Location(40.64, -8.75), 9, 0));
    }

    @Test
    void removedHubIsHiddenButItsCodeStaysTaken() {
        hubs.add("HR-004", client, CENTRE);

        hubs.markRemoved("HR-004", REMOVED_AT);

        assertThat(hubs.find("HR-004")).isEmpty();
        assertThat(hubs.lock("HR-004")).isEmpty();
        assertThat(hubs.codeTaken("HR-004")).isTrue();
        assertThat(hubs.codeTaken("hr-004")).isTrue();
        assertThat(hubs.codeTaken("HR-404")).isFalse();
    }

    @Test
    void databaseRefusesADuplicateCode() {
        hubs.add("HR-005", client, CENTRE);

        assertThatThrownBy(() -> hubs.add("HR-005", client, CENTRE)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void notRetiredVehiclePutsTheHubInUse() {
        hubs.add("HR-006", client, CENTRE);
        fixtures.vehicle(client, "HR-006", "E_BIKE", "RETIRED");

        assertThat(hubs.inUse("HR-006")).isFalse();

        fixtures.vehicle(client, "HR-006", "E_SCOOTER", "UNAVAILABLE");

        assertThat(hubs.inUse("HR-006")).isTrue();
    }

    @Test
    void activeBookingPutsTheHubInUse() {
        hubs.add("HR-007", client, CENTRE);
        var bike= fixtures.vehicle(client, "HR-007", "E_BIKE", "RETIRED");
        fixtures.booking(bike, "HR-007", "CANCELLED");

        assertThat(hubs.inUse("HR-007")).isFalse();

        fixtures.booking(bike, "HR-007", "ACTIVE");

        assertThat(hubs.inUse("HR-007")).isTrue();
    }
}

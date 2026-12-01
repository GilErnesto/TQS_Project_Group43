package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.kpi.SlaRepository.HubAvailability;
import pt.ua.tqs.penedomove.kpi.SlaRepository.Interval;
import pt.ua.tqs.penedomove.kpi.SlaRepository.TicketCounts;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcSlaRepositoryIT {

    private static final Instant START= Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant END= Instant.parse("2026-11-03T00:00:00Z");
    private static final Instant BEFORE= Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private SlaRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("SLA Org");
    }

    private Instant at(String time) {
        return Instant.parse("2026-11-02T" + time + ":00Z");
    }

    private String vehicle(String hub, String state, Instant createdAt) {
        var code= fixtures.vehicle(client, hub, "E_BIKE", state);
        fixtures.createdAt(code, createdAt);
        return code;
    }

    private HubAvailability hub(String code, Interval... intervals) {
        return new HubAvailability(code, "Hub " + code, List.of(intervals));
    }

    @Test
    void availableTimeFollowsTheStateHistoryAtTheHub() {
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "UNAVAILABLE", hub, at("06:00"));
        fixtures.stateChange(bike, "UNAVAILABLE", "AVAILABLE", hub, at("18:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(
                hub(hub, new Interval(START, at("06:00")), new Interval(at("18:00"), END)));
    }

    @Test
    void overlappingAvailableVehiclesAreMergedIntoOneInterval() {
        var hub= fixtures.hub(client, 5);
        var first= vehicle(hub, "UNAVAILABLE", BEFORE);
        var second= vehicle(hub, "UNAVAILABLE", BEFORE);
        fixtures.stateChange(first, "UNAVAILABLE", "AVAILABLE", hub, at("08:00"));
        fixtures.stateChange(first, "AVAILABLE", "UNAVAILABLE", hub, at("12:00"));
        fixtures.stateChange(second, "UNAVAILABLE", "AVAILABLE", hub, at("10:00"));
        fixtures.stateChange(second, "AVAILABLE", "MAINTENANCE", hub, at("14:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(
                hub(hub, new Interval(at("08:00"), at("14:00"))));
    }

    @Test
    void vehicleWithoutHistoryKeepsItsCurrentStateSinceItWasCreated() {
        var hub= fixtures.hub(client, 5);
        vehicle(hub, "AVAILABLE", at("12:00"));
        vehicle(hub, "MAINTENANCE", BEFORE);

        assertThat(repository.availability(client, START, END)).containsExactly(hub(hub, new Interval(at("12:00"), END)));
    }

    @Test
    void beforeTheFirstChangeTheVehicleWasInItsPreviousStateAtThatHub() {
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "MAINTENANCE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "MAINTENANCE", hub, at("09:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(hub(hub, new Interval(START, at("09:00"))));
    }

    @Test
    void availabilityMovesWithTheVehicleToAnotherHub() {
        var centre= fixtures.hub(client, 5);
        var beach= fixtures.hub(client, 5);
        var bike= vehicle(centre, "AVAILABLE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "UNAVAILABLE", null, at("10:00"));
        fixtures.stateChange(bike, "UNAVAILABLE", "AVAILABLE", beach, at("11:00"));

        assertThat(repository.availability(client, START, END)).containsExactlyInAnyOrder(
                hub(centre, new Interval(START, at("10:00"))),
                hub(beach, new Interval(at("11:00"), END)));
    }

    @Test
    void listsHubsWithoutAvailableVehiclesAndLeavesOutOtherClients() {
        var empty= fixtures.hub(client, 5);
        var other= fixtures.client("Other SLA Org");
        var theirs= fixtures.hub(other, 5);
        var theirBike= fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE");
        fixtures.createdAt(theirBike, BEFORE);

        assertThat(repository.availability(client, START, END)).containsExactly(hub(empty));
    }

    @Test
    void ticketsDueInThePeriodCountClosedOnTimeAgainstLateOrStillOpen() {
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.ticket(bike, at("10:00"), at("09:00"));
        fixtures.ticket(bike, at("11:00"), at("11:00"));
        fixtures.ticket(bike, at("12:00"), at("13:00"));
        fixtures.ticket(bike, at("14:00"), null);
        fixtures.ticket(bike, BEFORE, BEFORE);
        fixtures.ticket(bike, END, END);
        var other= fixtures.client("Other SLA Org");
        var theirs= fixtures.hub(other, 5);
        fixtures.ticket(fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE"), at("10:00"), at("09:00"));

        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(4, 2));
    }

    @Test
    void targetsAreTheOnesAgreedWithTheClient() {
        fixtures.slaTargets(client, 95, 90);

        assertThat(repository.targets(client)).isEqualTo(new SlaTargets(95.0, 90.0));
    }

    @Test
    void clientWithoutAgreedTargetsHasNone() {
        assertThat(repository.targets(client)).isEqualTo(new SlaTargets(null, null));
    }

    @Test
    void hubRemovedBeforeThePeriodIsLeftOutButOneRemovedDuringItStays() {
        var gone= fixtures.hub(client, 5);
        var closing= fixtures.hub(client, 5);
        fixtures.removeHub(gone, START);
        fixtures.removeHub(closing, at("12:00"));

        assertThat(repository.availability(client, START, END)).extracting(HubAvailability::hubCode)
                .containsExactly(closing);
    }
}

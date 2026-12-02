package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.kpi.UsageKpiRepository.HubUsage;
import pt.ua.tqs.penedomove.kpi.UsageKpiRepository.VehicleTypeUsage;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@SpringBootTest
@Transactional
class JdbcUsageKpiRepositoryIT {

    private static final Instant START= Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant END= Instant.parse("2026-11-03T00:00:00Z");

    @Autowired
    private UsageKpiRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("KPI Org");
    }

    private Instant at(String time) {
        return Instant.parse("2026-11-02T" + time + ":00Z");
    }

    @Test
    void countsEndedTripsStartedInThePeriodAtTheirStartHub() {
        var centre= fixtures.hub(client, 5);
        var beach= fixtures.hub(client, 3);
        var bike= fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        fixtures.trip(bike, centre, beach, at("08:00"), at("08:30"));
        fixtures.trip(bike, beach, centre, at("10:00"), at("10:10"));

        var hubs= repository.byHub(client, START, END);

        assertThat(hubs).containsExactlyInAnyOrder(
                new HubUsage(centre, "Hub " + centre, 5, 1, 1800),
                new HubUsage(beach, "Hub " + beach, 3, 1, 600));
    }

    @Test
    void leavesOutActiveTripsAndTripsStartedOutsideThePeriod() {
        var centre= fixtures.hub(client, 5);
        var bike= fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        var scooter= fixtures.vehicle(client, centre, "E_SCOOTER", "IN_USE");
        fixtures.trip(bike, centre, centre, Instant.parse("2026-11-01T23:50:00Z"), at("00:20"));
        fixtures.trip(bike, centre, centre, END, END.plusSeconds(600));
        fixtures.trip(scooter, centre, null, at("09:00"), null);
        fixtures.trip(bike, centre, centre, START, START.plusSeconds(60));

        var hubs= repository.byHub(client, START, END);

        assertThat(hubs).containsExactly(new HubUsage(centre, "Hub " + centre, 5, 1, 60));
    }

    @Test
    void listsEveryHubOfTheClientEvenWithoutTrips() {
        var quiet= fixtures.hub(client, 4);

        var hubs= repository.byHub(client, START, END);

        assertThat(hubs).containsExactly(new HubUsage(quiet, "Hub " + quiet, 4, 0, 0));
    }

    @Test
    void ignoresOtherClientsHubsAndTrips() {
        var mine= fixtures.hub(client, 5);
        var other= fixtures.client("Other KPI Org");
        var theirs= fixtures.hub(other, 5);
        var theirBike= fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE");
        fixtures.trip(theirBike, theirs, theirs, at("08:00"), at("09:00"));

        assertThat(repository.byHub(client, START, END)).containsExactly(new HubUsage(mine, "Hub " + mine, 5, 0, 0));
        assertThat(repository.byVehicleType(client, START, END)).isEmpty();
    }

    @Test
    void groupsByTypeCountingOnlyVehiclesThatAreNotRetired() {
        var centre= fixtures.hub(client, 10);
        var bike= fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        fixtures.vehicle(client, centre, "E_BIKE", "MAINTENANCE");
        fixtures.vehicle(client, centre, "E_BIKE", "RETIRED");
        fixtures.trip(bike, centre, centre, at("08:00"), at("08:15"));
        fixtures.trip(bike, centre, centre, at("09:00"), at("09:05"));

        var types= repository.byVehicleType(client, START, END);

        assertThat(types).containsExactly(new VehicleTypeUsage(VehicleType.E_BIKE, 2, 2, 1200));
    }

    @Test
    void listsTypesWithVehiclesButNoTripsAndTypesWithTripsButOnlyRetiredVehicles() {
        var centre= fixtures.hub(client, 10);
        fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        var oldScooter= fixtures.vehicle(client, centre, "E_SCOOTER", "RETIRED");
        fixtures.trip(oldScooter, centre, centre, at("08:00"), at("08:10"));

        var types= repository.byVehicleType(client, START, END);

        assertThat(types).containsExactly(
                new VehicleTypeUsage(VehicleType.E_BIKE, 1, 0, 0),
                new VehicleTypeUsage(VehicleType.E_SCOOTER, 0, 1, 600));
    }

    @Test
    void hubRemovedBeforeThePeriodIsLeftOutButOneRemovedDuringItStays() {
        var gone= fixtures.hub(client, 5);
        var closing= fixtures.hub(client, 5);
        fixtures.removeHub(gone, START);
        fixtures.removeHub(closing, at("12:00"));

        assertThat(repository.byHub(client, START, END)).extracting(HubUsage::hubCode).containsExactly(closing);
    }
}

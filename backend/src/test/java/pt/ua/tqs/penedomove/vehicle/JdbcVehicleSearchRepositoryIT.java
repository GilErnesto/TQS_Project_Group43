package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcVehicleSearchRepositoryIT {

    private static final int MINIMUM_BATTERY= 20;
    private static final double LAT= 41.2;
    private static final double LON= -7.9;

    @Autowired
    private VehicleSearchRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String near;
    private String far;
    private String bikeNear;
    private String scooterNear;
    private String bikeFar;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Search Org");
        near= fixtures.hub(client, 10, LAT, LON);
        far= fixtures.hub(client, 10, LAT + 0.1, LON);
        bikeNear= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        scooterNear= fixtures.vehicle(client, near, "E_SCOOTER", "AVAILABLE");
        bikeFar= fixtures.vehicle(client, far, "E_BIKE", "AVAILABLE");
        fixtures.battery(scooterNear, 60);
    }

    private static VehicleSearch at(String hubCode) {
        return VehicleSearch.of(hubCode, null, null, null);
    }

    @Test
    void onlyAvailableVehiclesWithEnoughBatteryAreReturned() {
        var reserved= fixtures.vehicle(client, near, "E_BIKE", "RESERVED");
        var inMaintenance= fixtures.vehicle(client, near, "E_BIKE", "MAINTENANCE");
        var lowBattery= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        var atTheMinimum= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        fixtures.battery(lowBattery, MINIMUM_BATTERY - 1);
        fixtures.battery(atTheMinimum, MINIMUM_BATTERY);

        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactlyInAnyOrder(bikeNear, scooterNear, atTheMinimum)
                .doesNotContain(reserved, inMaintenance, lowBattery);
    }

    @Test
    void eachRowShowsTheHubTheTypeAndTheBattery() {
        assertThat(repository.available(at(near), MINIMUM_BATTERY)).contains(
                new AvailableVehicleRow(near, "Hub " + near, null, scooterNear, VehicleType.E_SCOOTER, 60, client));
    }

    @Test
    void eachRowCarriesTheClientThatOwnsTheVehicle() {
        var otherClient= fixtures.client("Other Search Org");
        var otherBike= fixtures.vehicle(otherClient, near, "E_BIKE", "AVAILABLE");

        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode, AvailableVehicleRow::clientId)
                .containsExactlyInAnyOrder(
                        tuple(bikeNear, client), tuple(scooterNear, client), tuple(otherBike, otherClient));
    }

    @Test
    void filtersByHubIgnoringCase() {
        assertThat(repository.available(at(far.toLowerCase()), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(bikeFar);
    }

    @Test
    void filtersByType() {
        var scooters= VehicleSearch.of(near, VehicleType.E_SCOOTER, null, null);

        assertThat(repository.available(scooters, MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(scooterNear);
    }

    @Test
    void withALocationHubsComeNearestFirstWithTheirDistance() {
        var rows= repository.available(VehicleSearch.of(null, VehicleType.E_BIKE, LAT, LON), MINIMUM_BATTERY);

        assertThat(rows).extracting(AvailableVehicleRow::hubCode).startsWith(near, far);
        assertThat(rows.getFirst().distanceMetres()).isZero();
        assertThat(rows.get(1).distanceMetres()).isBetween(11_000L, 11_300L);
        assertThat(rows).extracting(AvailableVehicleRow::distanceMetres).isSorted();
    }

    @Test
    void withoutALocationThereIsNoDistance() {
        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::distanceMetres)
                .containsOnlyNulls();
    }

    @Test
    void insideAHubTheFullestBatteriesComeFirst() {
        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(bikeNear, scooterNear);
    }

    @Test
    void vehiclesAtARemovedHubAreNotOffered() {
        fixtures.removeHub(far, Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(repository.available(at(far), MINIMUM_BATTERY)).isEmpty();
    }
}

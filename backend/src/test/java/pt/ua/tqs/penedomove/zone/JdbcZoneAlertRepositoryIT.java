package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;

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
class JdbcZoneAlertRepositoryIT {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant RAISED_AT= Instant.parse("2026-12-01T10:00:01Z");

    @Autowired
    private ZoneAlertRepository alerts;

    @Autowired
    private JdbcClient jdbc;

    private String client;
    private String bike;
    private String rider;
    private String trip;
    private String zone;

    @BeforeEach
    void setUp() {
        var fixtures= new Fixtures(jdbc);
        client= fixtures.client("Alert Repo Org");
        var hub= fixtures.hub(client, 5);
        bike= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");
        rider= fixtures.user();
        trip= fixtures.startTrip(bike, hub, rider);
        zone= fixtures.zone(client, "Centro", 0, 0, 1, 1);
    }

    private String openAlert() {
        return alerts.open(new NewZoneAlert(trip, bike, rider, zone, 2.0, 3.0, READ_AT, RAISED_AT));
    }

    @Test
    void activeTripGivesTheUserAndTheClient() {
        assertThat(alerts.activeTrip(bike)).contains(new ActiveTrip(trip, rider, client));
        assertThat(alerts.activeTrip("NOPE-1")).isEmpty();
    }

    @Test
    void openedAlertShowsVehicleUserZonePositionAndReadingTime() {
        var id= openAlert();

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.vehicleCode()).isEqualTo(bike);
            assertThat(alert.userName()).isEqualTo("Rider");
            assertThat(alert.userEmail()).isEqualTo(rider + "@rider.test");
            assertThat(alert.zoneName()).isEqualTo("Centro");
            assertThat(alert.position()).isEqualTo(new Position(2.0, 3.0));
            assertThat(alert.readingAt()).isEqualTo(READ_AT);
            assertThat(alert.raisedAt()).isEqualTo(RAISED_AT);
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.OPEN);
        });
        assertThat(alerts.currentEpisode(trip)).contains(new Episode(id, ZoneAlertStatus.OPEN));
    }

    @Test
    void laterReadingsMoveTheLastPosition() {
        var id= openAlert();

        alerts.updatePosition(id, 2.5, 3.5, READ_AT.plusSeconds(5));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.position()).isEqualTo(new Position(2.5, 3.5));
            assertThat(alert.readingAt()).isEqualTo(READ_AT.plusSeconds(5));
        });
    }

    @Test
    void returningClosesTheAlertAndEndsTheEpisode() {
        var id= openAlert();

        alerts.endEpisode(id, READ_AT.plusSeconds(30));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.CLOSED);
            assertThat(alert.closeReason()).isEqualTo(CloseReason.RETURNED);
            assertThat(alert.closedAt()).isEqualTo(READ_AT.plusSeconds(30));
            assertThat(alert.closedBy()).isNull();
        });
        assertThat(alerts.currentEpisode(trip)).isEmpty();
    }

    @Test
    void adminCloseKeepsTheEpisodeUntilTheVehicleReturns() {
        var id= openAlert();

        alerts.close(id, "admin", READ_AT.plusSeconds(10));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.CLOSED);
            assertThat(alert.closeReason()).isEqualTo(CloseReason.ADMIN);
            assertThat(alert.closedBy()).isEqualTo("admin");
        });
        assertThat(alerts.currentEpisode(trip)).contains(new Episode(id, ZoneAlertStatus.CLOSED));

        alerts.endEpisode(id, READ_AT.plusSeconds(60));

        assertThat(alerts.currentEpisode(trip)).isEmpty();
        assertThat(alerts.find(id)).hasValueSatisfying(alert -> assertThat(alert.closeReason()).isEqualTo(CloseReason.ADMIN));
    }

    @Test
    void listsByStatusNewestFirst() {
        var id= openAlert();

        assertThat(alerts.list(ZoneAlertStatus.OPEN)).extracting(ZoneAlertView::id).contains(id);
        assertThat(alerts.list(ZoneAlertStatus.CLOSED)).extracting(ZoneAlertView::id).doesNotContain(id);
    }
}

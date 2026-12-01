package pt.ua.tqs.penedomove.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JpaFaultAlertRepositoryIT {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private FaultAlertRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    @Test
    void addedAlertKeepsVehicleAndHubCodesAndReplaceStoresTheTicket() {
        var vehicle= fixtures.vehicle();
        var ticket= fixtures.ticket(vehicle);
        var id= uuid();

        repository.add(new FaultAlert(id, vehicle, "HUB-01", "BRAKE", T, AlertStatus.OPEN, null));
        repository.replace(new FaultAlert(id, vehicle, "HUB-01", "BRAKE", T, AlertStatus.TICKETED, ticket));

        assertThat(repository.findById(id))
                .contains(new FaultAlert(id, vehicle, "HUB-01", "BRAKE", T, AlertStatus.TICKETED, ticket));
    }

    @Test
    void ticketMustBeARealMaintenanceTicket() {
        var vehicle= fixtures.vehicle();
        var id= uuid();
        repository.add(new FaultAlert(id, vehicle, null, "BRAKE", T, AlertStatus.OPEN, null));

        assertThatThrownBy(() -> repository.replace(new FaultAlert(id, vehicle, null, "BRAKE", T, AlertStatus.TICKETED, uuid())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownHubIsStoredAsNoHub() {
        var id= uuid();

        repository.add(new FaultAlert(id, fixtures.vehicle(), "HUB-UNKNOWN", "GPS", T, AlertStatus.OPEN, null));

        assertThat(repository.findById(id)).hasValueSatisfying(alert -> assertThat(alert.hubId()).isNull());
    }

    @Test
    void alertsAreFoundByStatusWithTheirCodes() {
        var first= fixtures.vehicle();
        var second= fixtures.vehicle();
        var open= new FaultAlert(uuid(), first, "HUB-01", "MOTOR", T, AlertStatus.OPEN, null);
        var ticketed= new FaultAlert(uuid(), second, null, "MOTOR", T, AlertStatus.TICKETED, fixtures.ticket(second));
        repository.add(open);
        repository.add(ticketed);

        assertThat(repository.findByStatus(AlertStatus.OPEN)).contains(open).doesNotContain(ticketed);
        assertThat(repository.findByStatus(AlertStatus.TICKETED)).contains(ticketed);
    }

    @Test
    void alertForAnUnknownVehicleIsRefused() {
        assertThatThrownBy(() -> repository.add(new FaultAlert(uuid(), "NOPE-1", null, "MOTOR", T, AlertStatus.OPEN, null)))
                .isInstanceOf(InvalidDataAccessApiUsageException.class);
    }
}

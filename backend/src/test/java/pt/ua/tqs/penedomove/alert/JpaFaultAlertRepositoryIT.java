package pt.ua.tqs.penedomove.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaFaultAlertRepositoryIT {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private FaultAlertRepository repository;

    @Test
    void savedAlertKeepsVehicleAndHubCodesAndSaveReplacesIt() {
        var id= uuid();

        repository.save(new FaultAlert(id, "EB-010", "HUB-01", "BRAKE", T, AlertStatus.OPEN, null));
        repository.save(new FaultAlert(id, "EB-010", "HUB-01", "BRAKE", T, AlertStatus.TICKETED, "T-1"));

        assertThat(repository.findById(id))
                .contains(new FaultAlert(id, "EB-010", "HUB-01", "BRAKE", T, AlertStatus.TICKETED, "T-1"));
    }

    @Test
    void unknownHubIsStoredAsNoHub() {
        var id= uuid();

        repository.save(new FaultAlert(id, "EB-011", "HUB-UNKNOWN", "GPS", T, AlertStatus.OPEN, null));

        assertThat(repository.findById(id)).hasValueSatisfying(alert -> assertThat(alert.hubId()).isNull());
    }

    @Test
    void alertsAreFoundByStatus() {
        var open= new FaultAlert(uuid(), "EB-012", null, "MOTOR", T, AlertStatus.OPEN, null);
        var ticketed= new FaultAlert(uuid(), "EB-013", null, "MOTOR", T, AlertStatus.TICKETED, "T-2");
        repository.save(open);
        repository.save(ticketed);

        assertThat(repository.findByStatus(AlertStatus.OPEN)).contains(open).doesNotContain(ticketed);
    }

    @Test
    void alertForAnUnknownVehicleIsRefused() {
        assertThatThrownBy(() -> repository.save(new FaultAlert(uuid(), "NOPE-1", null, "MOTOR", T, AlertStatus.OPEN, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

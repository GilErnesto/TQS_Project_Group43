package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class VehicleStateServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-28T10:00:00Z");

    @Autowired
    private VehicleRepository repository;

    @Autowired
    private JdbcClient jdbc;
    private List<Object> events;
    private VehicleStateService service;
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;

    @BeforeEach
    void setUp() {
        events= new ArrayList<>();
        service= new VehicleStateService(repository, events::add, 20);
        logger= (Logger) LoggerFactory.getLogger(VehicleStateService.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void batteryAtMinimumKeepsVehicleAvailable() {
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 20, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.AVAILABLE);
    }

    @Test
    void batteryBelowMinimumMakesAvailableVehicleUnavailable() {
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 19, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void rechargedVehicleBecomesAvailableAgain() {
        known("EB-001", VehicleState.UNAVAILABLE);

        service.handle(reading("EB-001", 20, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.AVAILABLE);
    }

    @Test
    void stillLowBatteryKeepsVehicleUnavailableWithoutEvents() {
        known("EB-001", VehicleState.UNAVAILABLE);

        service.handle(reading("EB-001", 5, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "UNAVAILABLE"})
    void faultMovesVehicleToMaintenance(VehicleState before) {
        known("EB-001", before);

        service.handle(reading("EB-001", 80, "MOTOR"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", NOW));
    }

    @Test
    void maintenanceVehicleStaysInMaintenanceWhateverTheBattery() {
        known("EB-001", VehicleState.MAINTENANCE);

        service.handle(reading("EB-001", 100, null));
        service.handle(reading("EB-001", 3, null));
        service.handle(reading("EB-001", 50, "BRAKE"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void retiredVehicleNeverChangesState() {
        known("EB-001", VehicleState.RETIRED);

        service.handle(reading("EB-001", 3, null));
        service.handle(reading("EB-001", 90, "GPS"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.RETIRED);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void lowBatteryDuringTripIsIgnored() {
        known("EB-001", VehicleState.IN_USE);

        service.handle(reading("EB-001", 10, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.IN_USE);
        assertThat(repository.findById("EB-001").orElseThrow().batteryPercent()).isEqualTo(10);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void faultDuringTripMovesToMaintenanceAndRaisesEvent() {
        known("EB-001", VehicleState.IN_USE);

        service.handle(reading("EB-001", 70, "BRAKE"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(
                new VehicleFaulted("EB-001", "HUB-01", "BRAKE", NOW), new ActiveTripFaulted("EB-001", "BRAKE"));
    }

    @Test
    void faultOnReservedVehicleMovesToMaintenanceAndRaisesEvent() {
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 70, "MOTOR"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(
                new VehicleFaulted("EB-001", "HUB-01", "MOTOR", NOW), new ReservationAtRisk("EB-001"));
    }

    @Test
    void lowBatteryOnReservedVehicleMakesItUnavailableAndRaisesEvent() {
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 19, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).containsExactly(new ReservationAtRisk("EB-001"));
    }

    @Test
    void healthyReadingOnReservedVehicleChangesNothing() {
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 60, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.RESERVED);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void everyReadingStoresBatteryAndTimestamp() {
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 64, null));

        var vehicle= repository.findById("EB-001").orElseThrow();
        assertThat(vehicle.batteryPercent()).isEqualTo(64);
        assertThat(vehicle.lastReadingAt()).isEqualTo(NOW);
    }

    @Test
    void faultWithoutHubStillRaisesFaultEvent() {
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(new TelemetryReading("EB-001", NOW, 80, 40.64, -8.65, null, false, "GPS"));

        assertThat(stateEvents()).containsExactly(new VehicleFaulted("EB-001", null, "GPS", NOW));
    }

    @Test
    void repeatedFaultReadingsRaiseOnlyOneFaultEvent() {
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 80, "MOTOR"));
        service.handle(reading("EB-001", 80, "MOTOR"));
        service.handle(reading("EB-001", 80, "BRAKE"));

        assertThat(stateEvents()).hasSize(1);
    }

    @Test
    void stateChangesKeepTheVehiclesOrganisation() {
        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null, Fixtures.OTHER_DEMO_CLIENT, VehicleType.E_BIKE));

        service.handle(reading("EB-001", 10, null));

        assertThat(repository.findById("EB-001").orElseThrow().clientId()).isEqualTo(Fixtures.OTHER_DEMO_CLIENT);
    }

    @Test
    void stateChangesKeepTheVehicleType() {
        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null, Fixtures.DEMO_CLIENT, VehicleType.E_SCOOTER));

        service.handle(reading("EB-001", 10, null));

        assertThat(repository.findById("EB-001").orElseThrow().type()).isEqualTo(VehicleType.E_SCOOTER);
    }

    @Test
    void everyStateChangeIsRecordedWithTheHubAndCause() {
        var code= new Fixtures(jdbc).vehicle();
        known(code, VehicleState.AVAILABLE);

        service.handle(reading(code, 10, null));
        service.handle(reading(code, 5, null));
        service.handle(reading(code, 90, null));

        var changes= jdbc.sql("""
                SELECT c.from_state || '>' || c.to_state || '@' || coalesce(h.code, '-') || '/' || c.cause
                FROM vehicle_state_change c
                JOIN vehicle v ON v.id = c.vehicle_id
                LEFT JOIN hub h ON h.id = c.hub_id
                WHERE v.code = ? ORDER BY c.id""").param(code).query(String.class).list();
        assertThat(changes).containsExactly("AVAILABLE>UNAVAILABLE@HUB-01/TELEMETRY", "UNAVAILABLE>AVAILABLE@HUB-01/TELEMETRY");
    }

    @Test
    void readingStoresTheLastPositionAndTheReportedHub() {
        var code= new Fixtures(jdbc).vehicle();

        service.handle(new TelemetryReading(code, NOW, 80, 40.65, -8.66, null, false, null));
        assertThat(position(code)).isEqualTo("40.65 -8.66 -");

        service.handle(reading(code, 80, null));
        assertThat(position(code)).isEqualTo("40.64 -8.65 HUB-01");
    }

    private String position(String code) {
        return jdbc.sql("""
                SELECT ST_Y(v.last_position) || ' ' || ST_X(v.last_position) || ' ' || coalesce(h.code, '-')
                FROM vehicle v LEFT JOIN hub h ON h.id = v.hub_id WHERE v.code = ?""")
                .param(code).query(String.class).single();
    }

    @Test
    void unknownVehicleIsRejectedAndLogged() {
        service.handle(reading("EB-999", 50, "MOTOR"));

        assertThat(repository.findById("EB-999")).isEmpty();
        assertThat(stateEvents()).isEmpty();
        assertThat(logs.list)
                .anySatisfy(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                    assertThat(event.getFormattedMessage()).contains("EB-999");
                });
    }

    private void known(String id, VehicleState state) {
        repository.save(new Vehicle(id, state, 100, null, Fixtures.DEMO_CLIENT, VehicleType.E_BIKE));
    }

    private VehicleState stateOf(String id) {
        return repository.findById(id).orElseThrow().state();
    }

    @Test
    void everyReadingOfAKnownVehicleAnnouncesItsPosition() {
        service.handle(reading("EB-001", 80, null));
        service.handle(reading("NOPE-1", 80, null));

        assertThat(events).filteredOn(VehiclePositionReported.class::isInstance)
                .containsExactly(new VehiclePositionReported("EB-001", 40.64, -8.65, NOW));
    }

    private List<Object> stateEvents() {
        return events.stream().filter(event -> !(event instanceof VehiclePositionReported)).toList();
    }

    private static TelemetryReading reading(String id, int battery, String fault) {
        return new TelemetryReading(id, NOW, battery, 40.64, -8.65, "HUB-01", true, fault);
    }
}

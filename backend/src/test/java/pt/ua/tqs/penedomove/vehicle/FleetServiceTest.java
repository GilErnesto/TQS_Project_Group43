package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FleetServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final FleetFilter FILTER= new FleetFilter(Set.of(VehicleState.AVAILABLE), Set.of(), Set.of(), Set.of());

    private VehicleRegistry registry;
    private FleetService service;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        service= new FleetService(registry, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(10));
    }

    private static FleetRow row(VehicleState state, Instant lastReadingAt) {
        return new FleetRow("EB-001", VehicleType.E_BIKE, "Riese 3", state, 80, "HUB-01", "c1", "Penedo", lastReadingAt);
    }

    private boolean overdue(FleetRow row) {
        given(registry.fleet(FILTER)).willReturn(List.of(row));
        return service.fleet(FILTER).getFirst().telemetryOverdue();
    }

    @Test
    void recentReadingIsNotHighlighted() {
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minusSeconds(30)))).isFalse();
    }

    @Test
    void readingExactlyTenMinutesOldIsNotYetHighlighted() {
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minus(Duration.ofMinutes(10))))).isFalse();
    }

    @Test
    void readingOlderThanTenMinutesIsHighlighted() {
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minus(Duration.ofMinutes(10)).minusSeconds(1)))).isTrue();
    }

    @Test
    void vehicleThatNeverReportedIsHighlighted() {
        assertThat(overdue(row(VehicleState.UNAVAILABLE, null))).isTrue();
    }

    @Test
    void retiredVehicleIsNeverHighlighted() {
        assertThat(overdue(row(VehicleState.RETIRED, null))).isFalse();
        assertThat(overdue(row(VehicleState.RETIRED, NOW.minus(Duration.ofDays(30))))).isFalse();
    }

    @Test
    void listCarriesEveryFieldOfTheRow() {
        given(registry.fleet(FILTER)).willReturn(List.of(row(VehicleState.MAINTENANCE, NOW)));

        assertThat(service.fleet(FILTER)).containsExactly(new FleetVehicle(
                "EB-001", VehicleType.E_BIKE, "Riese 3", VehicleState.MAINTENANCE, 80, "HUB-01", "c1", "Penedo", NOW, false));
    }
}

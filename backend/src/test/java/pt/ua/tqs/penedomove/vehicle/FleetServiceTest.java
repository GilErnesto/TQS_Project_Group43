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
import pt.ua.tqs.penedomove.hub.Location;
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
        return new FleetRow("EB-001", VehicleType.E_BIKE, "Riese 3", state, 80, "HUB-01", "c1", "Penedo", lastReadingAt,
                new Location(41.5, -7.6));
    }

    private boolean overdue(FleetRow row) {
        given(registry.fleet(FILTER)).willReturn(List.of(row));
        return service.fleet(FILTER).getFirst().telemetryOverdue();
    }

    @Test
    void recentReadingIsNotHighlighted() {
        // Testa: que uma leitura de há 30 segundos não marca o veículo como atrasado.
        // Como: registry mock devolve uma linha AVAILABLE com leitura 30 segundos antes do relógio fixo.
        // Espera: telemetryOverdue é false.
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minusSeconds(30)))).isFalse();
    }

    @Test
    void readingExactlyTenMinutesOldIsNotYetHighlighted() {
        // Testa: que uma leitura com exatamente dez minutos ainda não conta como atrasada.
        // Como: linha AVAILABLE com leitura a exatamente 10 minutos de NOW, o limite configurado.
        // Espera: telemetryOverdue é false.
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minus(Duration.ofMinutes(10))))).isFalse();
    }

    @Test
    void readingOlderThanTenMinutesIsHighlighted() {
        // Testa: que uma leitura mais antiga do que dez minutos marca o veículo como atrasado.
        // Como: linha AVAILABLE com leitura 10 minutos e 1 segundo antes de NOW.
        // Espera: telemetryOverdue é true.
        assertThat(overdue(row(VehicleState.AVAILABLE, NOW.minus(Duration.ofMinutes(10)).minusSeconds(1)))).isTrue();
    }

    @Test
    void vehicleThatNeverReportedIsHighlighted() {
        // Testa: que um veículo sem nenhuma leitura é sempre marcado como atrasado.
        // Como: linha UNAVAILABLE com lastReadingAt nulo.
        // Espera: telemetryOverdue é true.
        assertThat(overdue(row(VehicleState.UNAVAILABLE, null))).isTrue();
    }

    @Test
    void retiredVehicleIsNeverHighlighted() {
        // Testa: que veículos RETIRED nunca são marcados como atrasados, com ou sem leitura.
        // Como: duas linhas RETIRED, uma sem leitura e outra com leitura de há 30 dias.
        // Espera: telemetryOverdue é false nas duas.
        assertThat(overdue(row(VehicleState.RETIRED, null))).isFalse();
        assertThat(overdue(row(VehicleState.RETIRED, NOW.minus(Duration.ofDays(30))))).isFalse();
    }

    @Test
    void listCarriesEveryFieldOfTheRow() {
        // Testa: que o serviço copia todos os campos da linha do registo para o FleetVehicle devolvido.
        // Como: registry mock devolve uma linha MAINTENANCE com leitura em NOW, comparada com um FleetVehicle esperado.
        // Espera: lista com um único FleetVehicle igual ao esperado, com telemetryOverdue false.
        given(registry.fleet(FILTER)).willReturn(List.of(row(VehicleState.MAINTENANCE, NOW)));

        assertThat(service.fleet(FILTER)).containsExactly(new FleetVehicle(
                "EB-001", VehicleType.E_BIKE, "Riese 3", VehicleState.MAINTENANCE, 80, "HUB-01", "c1", "Penedo", NOW, false,
                new Location(41.5, -7.6)));
    }
}

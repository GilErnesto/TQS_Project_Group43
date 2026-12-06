package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.kpi.UsageKpiRepository.HubUsage;
import pt.ua.tqs.penedomove.kpi.UsageKpiRepository.VehicleTypeUsage;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class UsageKpiServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-02T12:00:00Z");
    private static final LocalDate PAST_DAY= LocalDate.parse("2026-11-02");
    private static final Instant PAST_DAY_START= Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant PAST_DAY_END= Instant.parse("2026-11-03T00:00:00Z");

    private UsageKpiRepository repository;
    private UsageKpiService service;

    @BeforeEach
    void setUp() {
        repository= mock(UsageKpiRepository.class);
        service= new UsageKpiService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        given(repository.byHub(any(), any(), any())).willReturn(List.of());
        given(repository.byVehicleType(any(), any(), any())).willReturn(List.of());
    }

    @Test
    void hubRateDividesMinutesInUseByCapacityTimesPeriodMinutes() {
        // Testa: que a taxa do hub é o tempo em uso a dividir pela capacidade vezes os minutos do período.
        // Como: repositório mock com HUB-01 de capacidade 10, 3 viagens e 7200 s em uso, para o dia 2026-11-02.
        // Espera: byHub tem uma linha com 3 viagens, 120 minutos e taxa 0.0083.
        given(repository.byHub("A", PAST_DAY_START, PAST_DAY_END))
                .willReturn(List.of(new HubUsage("HUB-01", "Centro", 10, 3, 7200)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byHub()).containsExactly(new HubKpi("HUB-01", "Centro", 3, 120, 0.0083));
    }

    @Test
    void vehicleTypeRateUsesTheTypesVehicleCountAndTotalAddsTheTypesUp() {
        // Testa: que a taxa por tipo usa o número de veículos desse tipo e que o total soma os tipos.
        // Como: repositório mock com E_BIKE (2 veículos, 4 viagens, 86400 s) e E_SCOOTER (2 veículos, 1 viagem, 0 s).
        // Espera: E_BIKE com 1440 minutos e taxa 0.5, E_SCOOTER com taxa 0.0 e total de 5 viagens, 1440 minutos e taxa 0.25.
        given(repository.byVehicleType("A", PAST_DAY_START, PAST_DAY_END)).willReturn(List.of(
                new VehicleTypeUsage(VehicleType.E_BIKE, 2, 4, 1440 * 60),
                new VehicleTypeUsage(VehicleType.E_SCOOTER, 2, 1, 0)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byVehicleType()).containsExactly(
                new VehicleTypeKpi(VehicleType.E_BIKE, 4, 1440, 0.5),
                new VehicleTypeKpi(VehicleType.E_SCOOTER, 1, 0, 0.0));
        assertThat(kpis.total()).isEqualTo(new Usage(5, 1440, 0.25));
    }

    @Test
    void periodInProgressOnlyCountsMinutesElapsedUntilNow() {
        // Testa: que um período em curso conta apenas os minutos decorridos até ao momento atual.
        // Como: relógio fixo às 12:00 UTC de 2026-12-02; HUB-01 com capacidade 1 e 360 minutos em uso, para hoje.
        // Espera: a taxa do primeiro hub é 0.5, porque já decorreram 720 minutos do dia.
        var today= LocalDate.parse("2026-12-02");
        given(repository.byHub("A", Instant.parse("2026-12-02T00:00:00Z"), Instant.parse("2026-12-03T00:00:00Z")))
                .willReturn(List.of(new HubUsage("HUB-01", "Centro", 1, 1, 360 * 60)));

        var kpis= service.usage("A", KpiPeriod.DAY, today);

        assertThat(kpis.byHub().getFirst().utilizationRate()).isEqualTo(0.5);
    }

    @Test
    void futurePeriodHasZeroRatesInsteadOfDividingByZero() {
        // Testa: que um período futuro dá taxa zero em vez de uma divisão por zero.
        // Como: repositório mock com um hub e um tipo de 5 veículos sem uso; pede a semana de 2027-01-15.
        // Espera: as taxas do hub, do tipo e do total são todas zero.
        given(repository.byHub(any(), any(), any())).willReturn(List.of(new HubUsage("HUB-01", "Centro", 5, 0, 0)));
        given(repository.byVehicleType(any(), any(), any()))
                .willReturn(List.of(new VehicleTypeUsage(VehicleType.E_BIKE, 5, 0, 0)));

        var kpis= service.usage("A", KpiPeriod.WEEK, LocalDate.parse("2027-01-15"));

        assertThat(kpis.byHub().getFirst().utilizationRate()).isZero();
        assertThat(kpis.byVehicleType().getFirst().utilizationRate()).isZero();
        assertThat(kpis.total().utilizationRate()).isZero();
    }

    @Test
    void typeWithTripsButNoActiveVehiclesHasZeroRate() {
        // Testa: que um tipo com viagens mas sem veículos ativos tem taxa zero.
        // Como: repositório mock com E_SCOOTER de 0 veículos, 2 viagens e 600 s em uso, para o dia 2026-11-02.
        // Espera: o tipo tem 2 viagens, 10 minutos e taxa 0.0, e o total tem os mesmos valores.
        given(repository.byVehicleType(any(), any(), any()))
                .willReturn(List.of(new VehicleTypeUsage(VehicleType.E_SCOOTER, 0, 2, 600)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byVehicleType()).containsExactly(new VehicleTypeKpi(VehicleType.E_SCOOTER, 2, 10, 0.0));
        assertThat(kpis.total()).isEqualTo(new Usage(2, 10, 0.0));
    }

    @Test
    void minutesInUseAreRoundedToTheNearestMinute() {
        // Testa: que os minutos em uso de cada hub são arredondados ao minuto mais próximo.
        // Como: repositório mock com dois hubs, de 89 s e de 91 s em uso, para o dia 2026-11-02.
        // Espera: os minutos por hub são 1 e 2, pela ordem dos hubs.
        given(repository.byHub(any(), any(), any())).willReturn(List.of(
                new HubUsage("HUB-01", "Centro", 1, 1, 89),
                new HubUsage("HUB-02", "Praia", 1, 1, 91)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byHub()).extracting(HubKpi::minutesInUse).containsExactly(1L, 2L);
    }

    @Test
    void responseNamesThePeriodAndItsFirstAndLastDay() {
        // Testa: que a resposta indica o tipo de período e o primeiro e o último dia da semana pedida.
        // Como: pede a semana que contém 2026-11-02 ao UsageKpiService e lê period, from e to do resultado.
        // Espera: period é WEEK, from é 2026-11-02 e to é 2026-11-08.
        var kpis= service.usage("A", KpiPeriod.WEEK, PAST_DAY);

        assertThat(kpis.period()).isEqualTo(KpiPeriod.WEEK);
        assertThat(kpis.from()).isEqualTo(LocalDate.parse("2026-11-02"));
        assertThat(kpis.to()).isEqualTo(LocalDate.parse("2026-11-08"));
    }

    @Test
    void missingDateMeansTodayInLisbon() {
        // Testa: que, sem data, o período usa o dia de hoje em Lisboa, mesmo quando em UTC ainda é o dia anterior.
        // Como: relógio fixo às 23:30 UTC de 2026-07-01 (já 2 de julho em Lisboa); pede o dia sem data.
        // Espera: from é 2026-07-02.
        var lateSummerNight= Clock.fixed(Instant.parse("2026-07-01T23:30:00Z"), ZoneOffset.UTC);
        var kpis= new UsageKpiService(repository, lateSummerNight).usage("A", KpiPeriod.DAY, null);

        assertThat(kpis.from()).isEqualTo(LocalDate.parse("2026-07-02"));
    }
}

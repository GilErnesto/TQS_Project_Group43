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
        given(repository.byHub("A", PAST_DAY_START, PAST_DAY_END))
                .willReturn(List.of(new HubUsage("HUB-01", "Centro", 10, 3, 7200)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byHub()).containsExactly(new HubKpi("HUB-01", "Centro", 3, 120, 0.0083));
    }

    @Test
    void vehicleTypeRateUsesTheTypesVehicleCountAndTotalAddsTheTypesUp() {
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
        var today= LocalDate.parse("2026-12-02");
        given(repository.byHub("A", Instant.parse("2026-12-02T00:00:00Z"), Instant.parse("2026-12-03T00:00:00Z")))
                .willReturn(List.of(new HubUsage("HUB-01", "Centro", 1, 1, 360 * 60)));

        var kpis= service.usage("A", KpiPeriod.DAY, today);

        assertThat(kpis.byHub().getFirst().utilizationRate()).isEqualTo(0.5);
    }

    @Test
    void futurePeriodHasZeroRatesInsteadOfDividingByZero() {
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
        given(repository.byVehicleType(any(), any(), any()))
                .willReturn(List.of(new VehicleTypeUsage(VehicleType.E_SCOOTER, 0, 2, 600)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byVehicleType()).containsExactly(new VehicleTypeKpi(VehicleType.E_SCOOTER, 2, 10, 0.0));
        assertThat(kpis.total()).isEqualTo(new Usage(2, 10, 0.0));
    }

    @Test
    void minutesInUseAreRoundedToTheNearestMinute() {
        given(repository.byHub(any(), any(), any())).willReturn(List.of(
                new HubUsage("HUB-01", "Centro", 1, 1, 89),
                new HubUsage("HUB-02", "Praia", 1, 1, 91)));

        var kpis= service.usage("A", KpiPeriod.DAY, PAST_DAY);

        assertThat(kpis.byHub()).extracting(HubKpi::minutesInUse).containsExactly(1L, 2L);
    }

    @Test
    void responseNamesThePeriodAndItsFirstAndLastDay() {
        var kpis= service.usage("A", KpiPeriod.WEEK, PAST_DAY);

        assertThat(kpis.period()).isEqualTo(KpiPeriod.WEEK);
        assertThat(kpis.from()).isEqualTo(LocalDate.parse("2026-11-02"));
        assertThat(kpis.to()).isEqualTo(LocalDate.parse("2026-11-08"));
    }

    @Test
    void missingDateMeansTodayInLisbon() {
        var lateSummerNight= Clock.fixed(Instant.parse("2026-07-01T23:30:00Z"), ZoneOffset.UTC);
        var kpis= new UsageKpiService(repository, lateSummerNight).usage("A", KpiPeriod.DAY, null);

        assertThat(kpis.from()).isEqualTo(LocalDate.parse("2026-07-02"));
    }
}

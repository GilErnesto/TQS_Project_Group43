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
import pt.ua.tqs.penedomove.kpi.SlaRepository.HubAvailability;
import pt.ua.tqs.penedomove.kpi.SlaRepository.Interval;
import pt.ua.tqs.penedomove.kpi.SlaRepository.TicketCounts;

class SlaServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-02T12:00:00Z");
    private static final LocalDate PAST_MONDAY= LocalDate.parse("2026-11-02");
    private static final Instant PAST_WEEK_START= Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant PAST_WEEK_END= Instant.parse("2026-11-09T00:00:00Z");

    private SlaRepository repository;
    private SlaService service;

    @BeforeEach
    void setUp() {
        repository= mock(SlaRepository.class);
        service= new SlaService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        given(repository.targets("A")).willReturn(new SlaTargets(95.0, 90.0));
        given(repository.tickets(any(), any(), any())).willReturn(new TicketCounts(0, 0));
    }

    private static Instant t(String instant) {
        return Instant.parse(instant);
    }

    @Test
    void weekShowsTheWeeklyAvailabilityAndEachDayAgainstTheTarget() {
        given(repository.availability("A", PAST_WEEK_START, PAST_WEEK_END)).willReturn(List.of(new HubAvailability(
                "HUB-01", "Centro", List.of(
                        new Interval(PAST_WEEK_START, t("2026-11-02T12:00:00Z")),
                        new Interval(t("2026-11-03T00:00:00Z"), PAST_WEEK_END)))));

        var hub= service.report("A", KpiPeriod.WEEK, PAST_MONDAY).hubs().getFirst();

        assertThat(hub.hubCode()).isEqualTo("HUB-01");
        assertThat(hub.hubName()).isEqualTo("Centro");
        assertThat(hub.availabilityPct()).isEqualTo(92.9);
        assertThat(hub.belowTarget()).isTrue();
        assertThat(hub.days()).hasSize(7);
        assertThat(hub.days().get(0)).isEqualTo(new DayAvailability(PAST_MONDAY, 50.0, true));
        assertThat(hub.days().get(6)).isEqualTo(new DayAvailability(LocalDate.parse("2026-11-08"), 100.0, false));
    }

    @Test
    void weekInProgressOnlyLooksUntilNowAndLeavesFutureDaysEmpty() {
        var weekStart= t("2026-11-30T00:00:00Z");
        given(repository.availability("A", weekStart, NOW))
                .willReturn(List.of(new HubAvailability("HUB-01", "Centro", List.of(new Interval(weekStart, NOW)))));

        var hub= service.report("A", KpiPeriod.WEEK, LocalDate.parse("2026-12-02")).hubs().getFirst();

        assertThat(hub.availabilityPct()).isEqualTo(100.0);
        assertThat(hub.days()).extracting(DayAvailability::availabilityPct)
                .containsExactly(100.0, 100.0, 100.0, null, null, null, null);
        assertThat(hub.days()).extracting(DayAvailability::belowTarget)
                .containsExactly(false, false, false, false, false, false, false);
    }

    @Test
    void dayReportHasThatSingleDay() {
        var dayEnd= t("2026-11-03T00:00:00Z");
        given(repository.availability("A", PAST_WEEK_START, dayEnd)).willReturn(List.of(new HubAvailability(
                "HUB-01", "Centro", List.of(new Interval(t("2026-11-02T06:00:00Z"), dayEnd)))));

        var report= service.report("A", KpiPeriod.DAY, PAST_MONDAY);

        assertThat(report.period()).isEqualTo(KpiPeriod.DAY);
        assertThat(report.from()).isEqualTo(PAST_MONDAY);
        assertThat(report.to()).isEqualTo(PAST_MONDAY);
        assertThat(report.hubs().getFirst().availabilityPct()).isEqualTo(75.0);
        assertThat(report.hubs().getFirst().days()).containsExactly(new DayAvailability(PAST_MONDAY, 75.0, true));
    }

    @Test
    void hubWithoutAvailableVehiclesIsAtZero() {
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-02", "Praia", List.of())));

        var hub= service.report("A", KpiPeriod.DAY, PAST_MONDAY).hubs().getFirst();

        assertThat(hub.availabilityPct()).isEqualTo(0.0);
        assertThat(hub.belowTarget()).isTrue();
    }

    @Test
    void ticketsShowTheShareClosedWithinTheDeadline() {
        given(repository.tickets("A", PAST_WEEK_START, PAST_WEEK_END)).willReturn(new TicketCounts(10, 8));

        var tickets= service.report("A", KpiPeriod.WEEK, PAST_MONDAY).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(10, 8, 80.0, true));
    }

    @Test
    void ticketsOnlyCountDeadlinesAlreadyPassed() {
        given(repository.tickets("A", t("2026-11-30T00:00:00Z"), NOW)).willReturn(new TicketCounts(4, 4));

        var tickets= service.report("A", KpiPeriod.WEEK, LocalDate.parse("2026-12-02")).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(4, 4, 100.0, false));
    }

    @Test
    void noTicketsDueMeansNoPercentageAndNoHighlight() {
        var tickets= service.report("A", KpiPeriod.WEEK, PAST_MONDAY).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(0, 0, null, false));
    }

    @Test
    void reportShowsTheClientsTargets() {
        assertThat(service.report("A", KpiPeriod.DAY, PAST_MONDAY).targets()).isEqualTo(new SlaTargets(95.0, 90.0));
    }

    @Test
    void withoutAgreedTargetsNothingIsHighlighted() {
        given(repository.targets("B")).willReturn(new SlaTargets(null, null));
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-02", "Praia", List.of())));
        given(repository.tickets(any(), any(), any())).willReturn(new TicketCounts(2, 0));

        var report= service.report("B", KpiPeriod.DAY, PAST_MONDAY);

        assertThat(report.hubs().getFirst().belowTarget()).isFalse();
        assertThat(report.hubs().getFirst().days().getFirst().belowTarget()).isFalse();
        assertThat(report.tickets().belowTarget()).isFalse();
    }

    @Test
    void futurePeriodHasNoValues() {
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-01", "Centro", List.of())));

        var hub= service.report("A", KpiPeriod.DAY, LocalDate.parse("2027-01-10")).hubs().getFirst();

        assertThat(hub.availabilityPct()).isNull();
        assertThat(hub.belowTarget()).isFalse();
    }

    @Test
    void missingDateMeansTodayInLisbon() {
        var lateSummerNight= Clock.fixed(Instant.parse("2026-07-01T23:30:00Z"), ZoneOffset.UTC);
        var report= new SlaService(repository, lateSummerNight).report("A", KpiPeriod.DAY, null);

        assertThat(report.from()).isEqualTo(LocalDate.parse("2026-07-02"));
    }

    @Test
    void monthHasOneValuePerDayForTheExport() {
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-01", "Centro", List.of())));

        var report= service.report("A", KpiPeriod.MONTH, PAST_MONDAY);

        assertThat(report.from()).isEqualTo(LocalDate.parse("2026-11-01"));
        assertThat(report.to()).isEqualTo(LocalDate.parse("2026-11-30"));
        assertThat(report.hubs().getFirst().days()).hasSize(30);
    }
}

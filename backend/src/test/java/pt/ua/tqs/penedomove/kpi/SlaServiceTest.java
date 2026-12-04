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
        // Testa: que a semana mostra a disponibilidade semanal do hub e de cada dia, comparada com a meta.
        // Como: repositório mock com dois intervalos no HUB-01 (2 de novembro até às 12:00 e de 3 até ao fim da semana).
        // Espera: hub com 92.9 abaixo da meta e sete dias; o dia 1 tem 50.0 abaixo da meta e o dia 7 tem 100.0.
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
        // Testa: que uma semana em curso só conta até ao momento atual e deixa os dias futuros sem valor.
        // Como: relógio às 12:00 UTC de 2 de dezembro; HUB-01 disponível de 30 de novembro até agora, na semana atual.
        // Espera: a disponibilidade do hub é 100.0; os três primeiros dias são 100.0, os restantes null e nenhum abaixo da meta.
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
        // Testa: que o relatório diário tem apenas esse dia e calcula a disponibilidade desse dia.
        // Como: repositório mock com HUB-01 disponível das 06:00 até ao fim de 2 de novembro; pede esse dia.
        // Espera: período DAY, from e to iguais a 2026-11-02, disponibilidade 75.0 e um único dia abaixo da meta.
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
        // Testa: que um hub sem veículos disponíveis fica com disponibilidade zero e abaixo da meta.
        // Como: repositório mock devolve o HUB-02 sem intervalos; pede o relatório diário de 2026-11-02.
        // Espera: disponibilidade 0.0 e belowTarget verdadeiro.
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-02", "Praia", List.of())));

        var hub= service.report("A", KpiPeriod.DAY, PAST_MONDAY).hubs().getFirst();

        assertThat(hub.availabilityPct()).isEqualTo(0.0);
        assertThat(hub.belowTarget()).isTrue();
    }

    @Test
    void ticketsShowTheShareClosedWithinTheDeadline() {
        // Testa: que os tickets mostram a percentagem fechada dentro do prazo e se ficam abaixo da meta.
        // Como: repositório mock devolve 10 tickets com prazo no período, 8 fechados a tempo; pede a semana de 2026-11-02.
        // Espera: TicketSla com 10 tickets, 8 dentro do SLA, 80.0 por cento e abaixo da meta.
        given(repository.tickets("A", PAST_WEEK_START, PAST_WEEK_END)).willReturn(new TicketCounts(10, 8));

        var tickets= service.report("A", KpiPeriod.WEEK, PAST_MONDAY).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(10, 8, 80.0, true));
    }

    @Test
    void ticketsOnlyCountDeadlinesAlreadyPassed() {
        // Testa: que só contam os tickets cujo prazo já passou, usando o período até ao momento atual.
        // Como: relógio às 12:00 UTC de 2 de dezembro; repositório mock devolve 4 tickets fechados para a semana até agora.
        // Espera: TicketSla com 4 tickets, 4 dentro do SLA, 100.0 e sem ficar abaixo da meta.
        given(repository.tickets("A", t("2026-11-30T00:00:00Z"), NOW)).willReturn(new TicketCounts(4, 4));

        var tickets= service.report("A", KpiPeriod.WEEK, LocalDate.parse("2026-12-02")).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(4, 4, 100.0, false));
    }

    @Test
    void noTicketsDueMeansNoPercentageAndNoHighlight() {
        // Testa: que sem tickets com prazo no período não há percentagem nem destaque.
        // Como: usa o repositório mock com zero tickets por defeito e pede a semana de 2026-11-02.
        // Espera: TicketSla com 0 tickets, 0 dentro do SLA, percentagem null e sem destaque.
        var tickets= service.report("A", KpiPeriod.WEEK, PAST_MONDAY).tickets();

        assertThat(tickets).isEqualTo(new TicketSla(0, 0, null, false));
    }

    @Test
    void reportShowsTheClientsTargets() {
        // Testa: que o relatório mostra as metas acordadas com o cliente.
        // Como: repositório mock devolve as metas 95.0 e 90.0 para o cliente A; pede o relatório diário.
        // Espera: targets() é SlaTargets(95.0, 90.0).
        assertThat(service.report("A", KpiPeriod.DAY, PAST_MONDAY).targets()).isEqualTo(new SlaTargets(95.0, 90.0));
    }

    @Test
    void withoutAgreedTargetsNothingIsHighlighted() {
        // Testa: que sem metas acordadas nada fica assinalado como abaixo da meta.
        // Como: repositório mock do cliente B sem metas, com um hub sem disponibilidade e dois tickets por fechar; pede o dia 2026-11-02.
        // Espera: belowTarget é falso no hub, no primeiro dia e nos tickets.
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
        // Testa: que um período futuro não tem valores de disponibilidade nem destaque.
        // Como: repositório mock com HUB-01 sem intervalos; pede o relatório diário de 2027-01-10.
        // Espera: availabilityPct é null e belowTarget é falso.
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-01", "Centro", List.of())));

        var hub= service.report("A", KpiPeriod.DAY, LocalDate.parse("2027-01-10")).hubs().getFirst();

        assertThat(hub.availabilityPct()).isNull();
        assertThat(hub.belowTarget()).isFalse();
    }

    @Test
    void missingDateMeansTodayInLisbon() {
        // Testa: que, sem data, o relatório usa o dia de hoje em Lisboa, já 2 de julho quando em UTC ainda é 1.
        // Como: relógio fixo às 23:30 UTC de 1 de julho; pede o relatório diário sem data.
        // Espera: from é 2026-07-02.
        var lateSummerNight= Clock.fixed(Instant.parse("2026-07-01T23:30:00Z"), ZoneOffset.UTC);
        var report= new SlaService(repository, lateSummerNight).report("A", KpiPeriod.DAY, null);

        assertThat(report.from()).isEqualTo(LocalDate.parse("2026-07-02"));
    }

    @Test
    void monthHasOneValuePerDayForTheExport() {
        // Testa: que o relatório mensal tem um valor por dia do mês, para a exportação.
        // Como: repositório mock com HUB-01 sem intervalos; pede o relatório mensal que contém 2026-11-02.
        // Espera: from é 2026-11-01, to é 2026-11-30 e o hub tem 30 dias.
        given(repository.availability(any(), any(), any()))
                .willReturn(List.of(new HubAvailability("HUB-01", "Centro", List.of())));

        var report= service.report("A", KpiPeriod.MONTH, PAST_MONDAY);

        assertThat(report.from()).isEqualTo(LocalDate.parse("2026-11-01"));
        assertThat(report.to()).isEqualTo(LocalDate.parse("2026-11-30"));
        assertThat(report.hubs().getFirst().days()).hasSize(30);
    }
}

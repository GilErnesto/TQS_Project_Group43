package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class KpiPeriodTest {

    @Test
    void weekRunsFromMondayToSundayAroundTheGivenDate() {
        // Testa: que a semana vai de segunda a domingo e inclui a data pedida, usando o fuso de Lisboa.
        // Como: calcula KpiPeriod.WEEK para 2026-12-02 e compara as datas e os instantes de início e fim.
        // Espera: intervalo de 2026-11-30 a 2026-12-06, com início 2026-11-30T00:00Z e fim 2026-12-07T00:00Z.
        var range= KpiPeriod.WEEK.range(LocalDate.parse("2026-12-02"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-11-30"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-12-06"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
    }

    @Test
    void monthUsesLisbonMidnightInSummerTime() {
        // Testa: que o mês de julho começa e acaba à meia-noite de Lisboa, em hora de verão (UTC+1).
        // Como: calcula KpiPeriod.MONTH para 2026-07-15 e compara as datas e os instantes de início e fim.
        // Espera: intervalo de 2026-07-01 a 2026-07-31, com instantes 2026-06-30T23:00Z e 2026-07-31T23:00Z.
        var range= KpiPeriod.MONTH.range(LocalDate.parse("2026-07-15"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-07-01"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-07-31"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-06-30T23:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-07-31T23:00:00Z"));
    }

    @Test
    void dayOfTheSpringClockChangeLastsTwentyThreeHours() {
        // Testa: que o dia da mudança de hora da primavera tem 23 horas em Lisboa.
        // Como: calcula KpiPeriod.DAY para 2026-03-29 e compara as datas e os instantes de início e fim.
        // Espera: o dia vai de 2026-03-29T00:00Z a 2026-03-29T23:00Z, ou seja, 23 horas.
        var range= KpiPeriod.DAY.range(LocalDate.parse("2026-03-29"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-03-29"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-03-29"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-03-29T00:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-03-29T23:00:00Z"));
    }
}

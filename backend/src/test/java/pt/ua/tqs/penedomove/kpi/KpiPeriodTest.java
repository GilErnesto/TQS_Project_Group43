package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class KpiPeriodTest {

    @Test
    void weekRunsFromMondayToSundayAroundTheGivenDate() {
        var range= KpiPeriod.WEEK.range(LocalDate.parse("2026-12-02"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-11-30"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-12-06"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
    }

    @Test
    void monthUsesLisbonMidnightInSummerTime() {
        var range= KpiPeriod.MONTH.range(LocalDate.parse("2026-07-15"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-07-01"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-07-31"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-06-30T23:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-07-31T23:00:00Z"));
    }

    @Test
    void dayOfTheSpringClockChangeLastsTwentyThreeHours() {
        var range= KpiPeriod.DAY.range(LocalDate.parse("2026-03-29"));

        assertThat(range.from()).isEqualTo(LocalDate.parse("2026-03-29"));
        assertThat(range.to()).isEqualTo(LocalDate.parse("2026-03-29"));
        assertThat(range.start()).isEqualTo(Instant.parse("2026-03-29T00:00:00Z"));
        assertThat(range.end()).isEqualTo(Instant.parse("2026-03-29T23:00:00Z"));
    }
}

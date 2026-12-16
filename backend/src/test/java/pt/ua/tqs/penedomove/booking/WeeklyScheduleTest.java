package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WeeklyScheduleTest {

    private static final Set<DayOfWeek> WEEKDAYS= EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    @Test
    void theDaysAreKeptAsABitMaskFromMonday() {
        // Testa: a codificação dos dias em recurring_booking.weekdays.
        // Como: segunda a sexta; depois só domingo.
        // Espera: 31 (bits 0 a 4) e 64 (bit 6), e os mesmos dias de volta.
        var weekdays= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));
        var sunday= WeeklySchedule.of(Set.of(DayOfWeek.SUNDAY), LocalTime.of(7, 30));

        assertThat(weekdays.weekdays()).isEqualTo(31);
        assertThat(weekdays.days()).isEqualTo(WEEKDAYS);
        assertThat(sunday.weekdays()).isEqualTo(64);
        assertThat(weekdays.zone()).isEqualTo(WeeklySchedule.LISBON);
    }

    @Test
    void theNextStartIsLaterTheSameDay() {
        // Testa: BR17, próxima ocorrência no mesmo dia.
        // Como: dias úteis às 07:30; agora segunda 07/12/2026 às 06:00 em Lisboa (inverno, UTC+0).
        // Espera: segunda às 07:30.
        var schedule= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));

        assertThat(schedule.nextAfter(Instant.parse("2026-12-07T06:00:00Z"))).isEqualTo(Instant.parse("2026-12-07T07:30:00Z"));
    }

    @Test
    void aStartThatIsNowIsNotTheNextOne() {
        // Testa: a ocorrência que começa exatamente agora já não é a próxima.
        // Como: dias úteis às 07:30; agora segunda às 07:30.
        // Espera: terça às 07:30.
        var schedule= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));

        assertThat(schedule.nextAfter(Instant.parse("2026-12-07T07:30:00Z"))).isEqualTo(Instant.parse("2026-12-08T07:30:00Z"));
    }

    @Test
    void afterFridayTheNextStartIsMonday() {
        // Testa: fim de semana sem ocorrências.
        // Como: dias úteis às 07:30; agora sexta 11/12 às 08:00.
        // Espera: segunda 14/12 às 07:30.
        var schedule= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));

        assertThat(schedule.nextAfter(Instant.parse("2026-12-11T08:00:00Z"))).isEqualTo(Instant.parse("2026-12-14T07:30:00Z"));
    }

    @Test
    void aWeeklyStartIsFoundAWeekLater() {
        // Testa: só um dia por semana, já passado hoje.
        // Como: só segunda às 07:30; agora segunda às 08:00.
        // Espera: a segunda seguinte.
        var schedule= WeeklySchedule.of(Set.of(DayOfWeek.MONDAY), LocalTime.of(7, 30));

        assertThat(schedule.nextAfter(Instant.parse("2026-12-07T08:00:00Z"))).isEqualTo(Instant.parse("2026-12-14T07:30:00Z"));
    }

    @Test
    void theLocalTimeIsKeptInSummerTime() {
        // Testa: a hora local mantém-se com a hora de verão.
        // Como: dias úteis às 07:30; agora segunda 29/06/2026 às 05:00 UTC (Lisboa UTC+1).
        // Espera: 07:30 em Lisboa, ou seja 06:30 UTC.
        var schedule= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));

        assertThat(schedule.nextAfter(Instant.parse("2026-06-29T05:00:00Z"))).isEqualTo(Instant.parse("2026-06-29T06:30:00Z"));
    }

    @ParameterizedTest
    @ValueSource(ints= {0, 128, -1})
    void aScheduleNeedsValidDays(int weekdays) {
        // Testa: a máscara tem de ter pelo menos um dia e só 7 bits.
        // Como: 0, 128 e -1.
        // Espera: erro.
        assertThatThrownBy(() -> new WeeklySchedule(weekdays, LocalTime.NOON, WeeklySchedule.LISBON))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

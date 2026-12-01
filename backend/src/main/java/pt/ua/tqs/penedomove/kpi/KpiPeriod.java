package pt.ua.tqs.penedomove.kpi;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

public enum KpiPeriod {
    DAY, WEEK, MONTH;

    public static final ZoneId ZONE= ZoneId.of("Europe/Lisbon");

    public PeriodRange range(LocalDate date) {
        var from= switch (this) {
            case DAY -> date;
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> date.withDayOfMonth(1);
        };
        var next= switch (this) {
            case DAY -> from.plusDays(1);
            case WEEK -> from.plusWeeks(1);
            case MONTH -> from.plusMonths(1);
        };
        return new PeriodRange(
                from, next.minusDays(1), from.atStartOfDay(ZONE).toInstant(), next.atStartOfDay(ZONE).toInstant());
    }
}

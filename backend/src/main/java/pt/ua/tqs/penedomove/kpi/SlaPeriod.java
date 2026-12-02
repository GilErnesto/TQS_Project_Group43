package pt.ua.tqs.penedomove.kpi;

import java.time.LocalDate;

public enum SlaPeriod {
    DAY, WEEK;

    PeriodRange range(LocalDate date) {
        return KpiPeriod.valueOf(name()).range(date);
    }
}

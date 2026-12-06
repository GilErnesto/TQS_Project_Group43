package pt.ua.tqs.penedomove.kpi;

import java.time.Instant;
import java.time.LocalDate;

public record PeriodRange(LocalDate from, LocalDate to, Instant start, Instant end) {
}

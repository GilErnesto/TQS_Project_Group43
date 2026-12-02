package pt.ua.tqs.penedomove.kpi;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.kpi.SlaRepository.HubAvailability;
import pt.ua.tqs.penedomove.kpi.SlaRepository.Interval;

@Service
public class SlaService {

    private final SlaRepository repository;
    private final Clock clock;

    SlaService(SlaRepository repository, Clock clock) {
        this.repository= repository;
        this.clock= clock;
    }

    public SlaReport report(String clientId, SlaPeriod period, LocalDate date) {
        var now= clock.instant();
        var range= period.range(date != null ? date : LocalDate.ofInstant(now, KpiPeriod.ZONE));
        var countedUntil= countedUntil(range.start(), range.end(), now);
        var targets= repository.targets(clientId);

        var hubs= repository.availability(clientId, range.start(), countedUntil).stream()
                .map(hub -> hubSla(hub, range, now, targets.availabilityPct()))
                .toList();

        var counts= repository.tickets(clientId, range.start(), countedUntil);
        var withinSlaPct= counts.due() == 0 ? null : pct(counts.withinSla(), counts.due());
        var tickets= new TicketSla(
                counts.due(), counts.withinSla(), withinSlaPct, below(withinSlaPct, targets.ticketsWithinSlaPct()));

        return new SlaReport(period, range.from(), range.to(), targets, hubs, tickets);
    }

    private static HubSla hubSla(HubAvailability hub, PeriodRange range, Instant now, Double target) {
        var days= range.from().datesUntil(range.to().plusDays(1))
                .map(day -> {
                    var dayRange= KpiPeriod.DAY.range(day);
                    var pct= availability(hub.available(), dayRange.start(), dayRange.end(), now);
                    return new DayAvailability(day, pct, below(pct, target));
                })
                .toList();
        var pct= availability(hub.available(), range.start(), range.end(), now);
        return new HubSla(hub.hubCode(), hub.hubName(), pct, below(pct, target), days);
    }

    private static Double availability(List<Interval> available, Instant start, Instant end, Instant now) {
        var until= countedUntil(start, end, now);
        if (!until.isAfter(start)) {
            return null;
        }
        var seconds= available.stream().mapToLong(interval -> overlap(interval, start, until)).sum();
        return pct(seconds, Duration.between(start, until).toSeconds());
    }

    private static Instant countedUntil(Instant start, Instant end, Instant now) {
        var until= now.isBefore(end) ? now : end;
        return until.isAfter(start) ? until : start;
    }

    private static long overlap(Interval interval, Instant start, Instant end) {
        var from= interval.from().isAfter(start) ? interval.from() : start;
        var to= interval.to().isBefore(end) ? interval.to() : end;
        return Math.max(0, Duration.between(from, to).toSeconds());
    }

    private static double pct(long part, long whole) {
        return Math.round(1000.0 * part / whole) / 10.0;
    }

    private static boolean below(Double value, Double target) {
        return value != null && target != null && value < target;
    }
}

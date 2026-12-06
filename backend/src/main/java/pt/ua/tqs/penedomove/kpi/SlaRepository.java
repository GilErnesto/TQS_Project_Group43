package pt.ua.tqs.penedomove.kpi;

import java.time.Instant;
import java.util.List;

public interface SlaRepository {

    SlaTargets targets(String clientId);

    List<HubAvailability> availability(String clientId, Instant start, Instant end);

    TicketCounts tickets(String clientId, Instant start, Instant end);

    record Interval(Instant from, Instant to) {
    }

    record HubAvailability(String hubCode, String hubName, List<Interval> available) {
    }

    record TicketCounts(long due, long withinSla) {
    }
}

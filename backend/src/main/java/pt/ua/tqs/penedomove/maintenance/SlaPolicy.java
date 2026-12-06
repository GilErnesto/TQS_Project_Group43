package pt.ua.tqs.penedomove.maintenance;

import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The SLA deadline of a ticket: the time it was opened plus the time allowed for its severity. */
@Component
class SlaPolicy {

    private final Duration blocking;
    private final Duration minor;

    SlaPolicy(
            @Value("${penedomove.maintenance.sla.blocking:24h}") Duration blocking,
            @Value("${penedomove.maintenance.sla.minor:72h}") Duration minor) {
        this.blocking= positive(blocking, "blocking");
        this.minor= positive(minor, "minor");
    }

    Instant deadline(Severity severity, Instant openedAt) {
        return openedAt.plus(switch (severity) {
            case BLOCKING -> blocking;
            case MINOR -> minor;
        });
    }

    private static Duration positive(Duration duration, String name) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(
                    "penedomove.maintenance.sla.%s must be a positive duration, was %s".formatted(name, duration));
        }
        return duration;
    }
}

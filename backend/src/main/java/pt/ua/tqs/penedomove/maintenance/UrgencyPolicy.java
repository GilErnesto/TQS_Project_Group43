package pt.ua.tqs.penedomove.maintenance;

import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Classifies an open ticket by the time left before its SLA deadline. Pure: the caller gives the current instant, so
 * the same rules serve the admin list (US10.2) and the technician list (US10.3).
 */
@Component
class UrgencyPolicy {

    private final Duration dueSoon;

    UrgencyPolicy(@Value("${penedomove.maintenance.sla.due-soon:4h}") Duration dueSoon) {
        if (dueSoon == null || dueSoon.isZero() || dueSoon.isNegative()) {
            throw new IllegalArgumentException(
                    "penedomove.maintenance.sla.due-soon must be a positive duration, was " + dueSoon);
        }
        this.dueSoon= dueSoon;
    }

    /** OVERDUE once the deadline has passed; DUE_SOON from {@code dueSoon} before it up to the deadline itself. */
    Urgency urgency(Instant deadline, Instant now) {
        if (now.isAfter(deadline)) {
            return Urgency.OVERDUE;
        }
        return Duration.between(now, deadline).compareTo(dueSoon) <= 0 ? Urgency.DUE_SOON : Urgency.ON_TRACK;
    }

    /** Whole minutes left, rounded down: a deadline missed by one second gives -1, never 0. */
    long minutesLeft(Instant deadline, Instant now) {
        // Duration.getSeconds() already rounds down (the nanoseconds part is never negative).
        return Math.floorDiv(Duration.between(now, deadline).getSeconds(), 60);
    }
}

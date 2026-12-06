package pt.ua.tqs.penedomove.hub;

import java.time.Instant;

public record HubChange(
        String hubCode,
        HubChangeAction action,
        HubTerms before,
        HubTerms after,
        String changedBy,
        Instant changedAt) {
}

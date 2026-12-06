package pt.ua.tqs.penedomove.organisation;

import java.time.Instant;

public record ClientChange(
        String clientId,
        ClientChangeAction action,
        ClientTerms before,
        ClientTerms after,
        String changedBy,
        Instant changedAt) {
}

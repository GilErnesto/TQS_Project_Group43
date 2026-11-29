package pt.ua.tqs.penedomove.resident;

import java.time.Instant;

public record ResidentRequest(
        String id, String accountId, String clientId, ResidentStatus status, Instant requestedAt) {
}

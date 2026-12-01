package pt.ua.tqs.penedomove.client;

import java.time.Instant;
import pt.ua.tqs.penedomove.resident.ResidentStatus;

record ResidentRequestView(
        String id, String accountId, String name, String email, ResidentStatus status, Instant requestedAt) {
}

package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record Charge(String id, ChargeKind kind, String tripId, String bookingId, BigDecimal amount,
        ChargeStatus status, Instant createdAt, Instant dueAt) {

    public Charge paid() {
        return new Charge(id, kind, tripId, bookingId, amount, ChargeStatus.PAID, createdAt, dueAt);
    }
}

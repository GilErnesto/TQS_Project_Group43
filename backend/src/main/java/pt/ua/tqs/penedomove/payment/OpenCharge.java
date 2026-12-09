package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

/** A charge the user still has to pay (pending or unpaid), as the user sees it (US4.3). */
public record OpenCharge(String id, ChargeKind kind, String tripId, String bookingId, BigDecimal amount,
        ChargeStatus status, Instant createdAt, Instant dueAt) {

    public OpenCharge paid() {
        return new OpenCharge(id, kind, tripId, bookingId, amount, ChargeStatus.PAID, createdAt, dueAt);
    }
}

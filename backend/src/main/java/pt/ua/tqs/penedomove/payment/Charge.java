package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

/** A stored charge, as the payment of it needs it. */
public record Charge(String id, String accountId, ChargeKind kind, BigDecimal amount, ChargeStatus status,
        Instant dueAt) {
}

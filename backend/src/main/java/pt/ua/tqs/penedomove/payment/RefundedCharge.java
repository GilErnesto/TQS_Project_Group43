package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

/** A charge whose money was given back to the user. */
record RefundedCharge(String id, ChargeKind kind, BigDecimal amount, ChargeStatus status, Instant refundedAt) {
}

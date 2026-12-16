package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A charge to be paid by the user. It is created as pending; taking the money through the {@link PaymentGateway} is
 * the job of the payments epic (US4.2), which reads the pending charges.
 *
 * @param tripId set for a {@link ChargeKind#TRIP} charge
 * @param bookingId set for a {@link ChargeKind#NO_SHOW} charge
 * @param dueAt until when the user may pay before the charge counts as unpaid (BR8)
 */
public record NewCharge(String accountId, ChargeKind kind, String tripId, String bookingId, BigDecimal amount,
        Instant createdAt, Instant dueAt) {
}

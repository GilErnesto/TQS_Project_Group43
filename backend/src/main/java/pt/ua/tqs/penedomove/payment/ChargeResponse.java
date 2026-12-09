package pt.ua.tqs.penedomove.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

record ChargeResponse(String id, ChargeKind kind, @Schema(nullable= true) String tripId,
        @Schema(nullable= true) String bookingId, BigDecimal amount, ChargeStatus status, Instant createdAt,
        Instant dueAt) {

    static ChargeResponse of(OpenCharge charge) {
        return new ChargeResponse(charge.id(), charge.kind(), charge.tripId(), charge.bookingId(), charge.amount(),
                charge.status(), charge.createdAt(), charge.dueAt());
    }
}

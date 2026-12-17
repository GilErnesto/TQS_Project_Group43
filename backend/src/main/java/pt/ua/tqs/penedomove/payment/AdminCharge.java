package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Instant;

record AdminCharge(
        String id,
        ChargeKind kind,
        BigDecimal amount,
        ChargeStatus status,
        Instant createdAt,
        Instant paidAt,
        String userName,
        String userEmail,
        String vehicleCode,
        String clientName) {
}

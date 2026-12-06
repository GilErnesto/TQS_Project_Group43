package pt.ua.tqs.penedomove.payment;

import java.time.Instant;

/** A payment method as PenedoMove stores it: only the gateway's reference and label, never the card or phone data. */
public record PaymentMethod(String id, String accountId, PaymentMethodType type, String gatewayReference, String label,
        Instant createdAt) {
}

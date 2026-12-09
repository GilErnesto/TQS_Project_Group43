package pt.ua.tqs.penedomove.payment;

import java.time.Instant;

/**
 * One request to the gateway to pay a charge with a payment method.
 *
 * @param gatewayReference the gateway's reference of the transaction
 */
public record PaymentAttempt(String id, String chargeId, String paymentMethodId, String gatewayReference,
        PaymentAttemptStatus status, Instant createdAt) {
}

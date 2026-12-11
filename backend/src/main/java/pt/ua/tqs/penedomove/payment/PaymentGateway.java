package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;

/**
 * Port to the payment provider. The adapter is chosen with {@code penedomove.payment.gateway}; business rules live in
 * {@link PaymentMethodService}, never in an adapter.
 */
public interface PaymentGateway {

    /** Registers a payment method with the provider; the details are not kept by PenedoMove. */
    GatewayRegistration register(PaymentMethodDetails details);

    /**
     * Removes a payment method from the provider. Idempotent: a reference that was already removed, or that the
     * provider no longer knows, is ignored.
     */
    void remove(String reference);

    /**
     * Charges an amount to a registered payment method. A provider that has already seen the idempotency key answers
     * with the result of that first request instead of charging again.
     *
     * @param reference the payment method's reference, as {@link #register} returned it
     * @param amount more than zero, in euros
     * @param idempotencyKey identifies the request; PenedoMove sends the id of the charge
     */
    GatewayCharge charge(String reference, BigDecimal amount, String idempotencyKey);

    /**
     * Gives the money of a charge back. A provider that has already seen the idempotency key does nothing more.
     *
     * @param transactionReference the charge's reference, as {@link GatewayCharge.Succeeded} carried it
     * @param amount more than zero, in euros
     * @param idempotencyKey identifies the request, apart from the one of the charge
     */
    void refund(String transactionReference, BigDecimal amount, String idempotencyKey);
}

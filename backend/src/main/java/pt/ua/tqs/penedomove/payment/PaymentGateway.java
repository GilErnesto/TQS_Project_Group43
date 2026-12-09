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

    /** Takes the amount, in euros, from the payment method with this reference. */
    GatewayCharge charge(String methodReference, BigDecimal amount);
}

package pt.ua.tqs.penedomove.payment;

/**
 * What the user types to register a payment method. It is sent to the payment gateway and never stored or logged by
 * PenedoMove: implementations mask every field in {@code toString()}.
 */
public sealed interface PaymentMethodDetails permits CardDetails, MbWayDetails {

    PaymentMethodType type();
}

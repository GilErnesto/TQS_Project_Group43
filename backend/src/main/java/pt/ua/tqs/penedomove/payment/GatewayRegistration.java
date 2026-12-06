package pt.ua.tqs.penedomove.payment;

/** The payment gateway's answer to a registration: a reference and a display label, or a refusal. */
public sealed interface GatewayRegistration {

    record Accepted(String reference, String label) implements GatewayRegistration {
    }

    record Refused(RefusalReason reason) implements GatewayRegistration {
    }
}

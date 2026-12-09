package pt.ua.tqs.penedomove.payment;

public sealed interface GatewayCharge {

    record Paid(String reference) implements GatewayCharge {
    }

    record Declined() implements GatewayCharge {
    }
}

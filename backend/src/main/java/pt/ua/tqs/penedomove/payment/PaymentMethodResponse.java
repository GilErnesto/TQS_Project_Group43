package pt.ua.tqs.penedomove.payment;

import java.time.Instant;

record PaymentMethodResponse(PaymentMethodType type, String label, Instant createdAt) {

    static PaymentMethodResponse of(PaymentMethod method) {
        return new PaymentMethodResponse(method.type(), method.label(), method.createdAt());
    }
}

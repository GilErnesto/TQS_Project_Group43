package pt.ua.tqs.penedomove.payment;

import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Payment attempts of US4.2: one row per request to the gateway to pay a charge. */
@Repository
class JdbcPaymentAttemptRepository implements PaymentAttemptRepository {

    private final JdbcClient jdbc;

    JdbcPaymentAttemptRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public void add(PaymentAttempt attempt) {
        jdbc.sql("""
                        INSERT INTO payment_attempt (id, charge_id, payment_method_id, gateway_reference, status, created_at)
                        VALUES (:id, :charge, :method, :reference, :status, :created)""")
                .param("id", UUID.fromString(attempt.id()))
                .param("charge", UUID.fromString(attempt.chargeId()))
                .param("method", UUID.fromString(attempt.paymentMethodId()))
                .param("reference", attempt.gatewayReference())
                .param("status", attempt.status().name())
                .param("created", attempt.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public boolean hasAny(String chargeId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM payment_attempt WHERE charge_id = :charge)")
                .param("charge", UUID.fromString(chargeId))
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<String> successfulReference(String chargeId) {
        return jdbc.sql("""
                        SELECT gateway_reference FROM payment_attempt
                        WHERE charge_id = :charge AND status = 'SUCCEEDED'
                        ORDER BY created_at DESC LIMIT 1""")
                .param("charge", UUID.fromString(chargeId))
                .query(String.class)
                .optional();
    }

    @Override
    public int expirePending(Collection<String> chargeIds) {
        if (chargeIds.isEmpty()) {
            return 0;
        }
        return jdbc.sql("UPDATE payment_attempt SET status = 'EXPIRED' WHERE charge_id IN (:ids) AND status = 'PENDING'")
                .param("ids", chargeIds.stream().map(UUID::fromString).toList())
                .update();
    }
}

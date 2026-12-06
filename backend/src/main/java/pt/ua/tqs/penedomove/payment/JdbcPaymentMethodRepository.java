package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores only the type, the gateway reference and the label; there is no column for card or phone data. */
@Repository
class JdbcPaymentMethodRepository implements PaymentMethodRepository {

    private final JdbcClient jdbc;

    JdbcPaymentMethodRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public void lockAccount(String accountId) {
        jdbc.sql("SELECT id FROM account WHERE id = :account FOR UPDATE")
                .param("account", UUID.fromString(accountId))
                .query(UUID.class)
                .optional();
    }

    @Override
    public Optional<PaymentMethod> active(String accountId) {
        return jdbc.sql("""
                        SELECT id, account_id, type, gateway_reference, label, created_at
                        FROM payment_method
                        WHERE account_id = :account AND removed_at IS NULL""")
                .param("account", UUID.fromString(accountId))
                .query((rs, row) -> new PaymentMethod(
                        rs.getString("id"),
                        rs.getString("account_id"),
                        PaymentMethodType.valueOf(rs.getString("type")),
                        rs.getString("gateway_reference"),
                        rs.getString("label"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    public void add(PaymentMethod method) {
        jdbc.sql("""
                        INSERT INTO payment_method (id, account_id, type, gateway_reference, label, created_at)
                        VALUES (:id, :account, :type, :reference, :label, :createdAt)""")
                .param("id", UUID.fromString(method.id()))
                .param("account", UUID.fromString(method.accountId()))
                .param("type", method.type().name())
                .param("reference", method.gatewayReference())
                .param("label", method.label())
                .param("createdAt", method.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void markRemoved(String id, Instant at) {
        jdbc.sql("UPDATE payment_method SET removed_at = :at WHERE id = :id AND removed_at IS NULL")
                .param("id", UUID.fromString(id))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }
}

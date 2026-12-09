package pt.ua.tqs.penedomove.payment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcChargeRepository implements ChargeRepository {

    private static final String SELECT_OPEN= """
            SELECT id, kind, trip_id, booking_id, amount, status, created_at, due_at FROM charge
            WHERE account_id = :account AND status IN ('PENDING', 'UNPAID')""";

    private final JdbcClient jdbc;

    JdbcChargeRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public String add(NewCharge charge) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO charge (id, account_id, kind, trip_id, booking_id, amount, status, created_at, due_at)
                        VALUES (:id, :account, :kind, :trip, :booking, :amount, 'PENDING', :created, :due)""")
                .param("id", id)
                .param("account", UUID.fromString(charge.accountId()))
                .param("kind", charge.kind().name())
                .param("trip", Uuids.orNull(charge.tripId()))
                .param("booking", Uuids.orNull(charge.bookingId()))
                .param("amount", charge.amount())
                .param("created", charge.createdAt().atOffset(ZoneOffset.UTC))
                .param("due", charge.dueAt().atOffset(ZoneOffset.UTC))
                .update();
        return id.toString();
    }

    @Override
    public List<Charge> open(String accountId) {
        return jdbc.sql(SELECT_OPEN + " ORDER BY created_at")
                .param("account", UUID.fromString(accountId))
                .query(JdbcChargeRepository::charge)
                .list();
    }

    @Override
    public Optional<Charge> lockOpen(String accountId, String chargeId) {
        UUID id;
        try {
            id= UUID.fromString(chargeId);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return jdbc.sql(SELECT_OPEN + " AND id = :id FOR UPDATE")
                .param("account", UUID.fromString(accountId))
                .param("id", id)
                .query(JdbcChargeRepository::charge)
                .optional();
    }

    @Override
    public void markPaid(String chargeId, Instant at) {
        jdbc.sql("UPDATE charge SET status = 'PAID', paid_at = :at WHERE id = :id")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(chargeId))
                .update();
    }

    @Override
    public void addAttempt(String chargeId, String paymentMethodId, String gatewayReference, boolean succeeded,
            Instant at) {
        jdbc.sql("""
                        INSERT INTO payment_attempt (id, charge_id, payment_method_id, gateway_reference, status, created_at)
                        VALUES (:id, :charge, :method, :reference, :status, :at)""")
                .param("id", UUID.randomUUID())
                .param("charge", UUID.fromString(chargeId))
                .param("method", UUID.fromString(paymentMethodId))
                .param("reference", gatewayReference)
                .param("status", succeeded ? "SUCCEEDED" : "REFUSED")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    private static Charge charge(ResultSet rs, int row) throws SQLException {
        return new Charge(rs.getString("id"), ChargeKind.valueOf(rs.getString("kind")), rs.getString("trip_id"),
                rs.getString("booking_id"), rs.getBigDecimal("amount"), ChargeStatus.valueOf(rs.getString("status")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("due_at", OffsetDateTime.class).toInstant());
    }

    @Override
    public boolean hasOpenCharges(String accountId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM charge
                                       WHERE account_id = :account AND status IN ('PENDING', 'UNPAID'))""")
                .param("account", UUID.fromString(accountId))
                .query(Boolean.class)
                .single();
    }
}

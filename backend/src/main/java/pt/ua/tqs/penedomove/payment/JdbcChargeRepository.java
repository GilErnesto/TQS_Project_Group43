package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcChargeRepository implements ChargeRepository {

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
    public boolean hasOpenCharges(String accountId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM charge
                                       WHERE account_id = :account AND status IN ('PENDING', 'UNPAID'))""")
                .param("account", UUID.fromString(accountId))
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<Charge> lock(String chargeId) {
        return jdbc.sql("""
                        SELECT id, account_id, kind, amount, status, due_at FROM charge
                        WHERE id = :id
                        FOR UPDATE""")
                .param("id", UUID.fromString(chargeId))
                .query((rs, row) -> new Charge(
                        rs.getString("id"),
                        rs.getString("account_id"),
                        ChargeKind.valueOf(rs.getString("kind")),
                        rs.getBigDecimal("amount"),
                        ChargeStatus.valueOf(rs.getString("status")),
                        rs.getObject("due_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    public void markPaid(String chargeId, Instant at) {
        jdbc.sql("UPDATE charge SET status = 'PAID', paid_at = :at WHERE id = :id AND status = 'PENDING'")
                .param("id", UUID.fromString(chargeId))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<OpenCharge> open(String accountId) {
        return jdbc.sql("""
                        SELECT id, kind, trip_id, booking_id, amount, status, created_at, due_at FROM charge
                        WHERE account_id = :account AND status IN ('PENDING', 'UNPAID')
                        ORDER BY created_at, id""")
                .param("account", UUID.fromString(accountId))
                .query((rs, row) -> new OpenCharge(
                        rs.getString("id"),
                        ChargeKind.valueOf(rs.getString("kind")),
                        rs.getString("trip_id"),
                        rs.getString("booking_id"),
                        rs.getBigDecimal("amount"),
                        ChargeStatus.valueOf(rs.getString("status")),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("due_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public void settle(String chargeId, Instant at) {
        jdbc.sql("""
                        UPDATE charge SET status = 'PAID', paid_at = :at
                        WHERE id = :id AND status IN ('PENDING', 'UNPAID')""")
                .param("id", UUID.fromString(chargeId))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void markRefunded(String chargeId) {
        jdbc.sql("UPDATE charge SET status = 'REFUNDED' WHERE id = :id AND status = 'PAID'")
                .param("id", UUID.fromString(chargeId))
                .update();
    }

    @Override
    public List<String> pendingWithoutAttempt(Instant now) {
        return jdbc.sql("""
                        SELECT c.id::text FROM charge c
                        WHERE c.status = 'PENDING' AND c.due_at > :now
                          AND NOT EXISTS (SELECT 1 FROM payment_attempt a WHERE a.charge_id = c.id)
                        ORDER BY c.created_at, c.id""")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(String.class)
                .list();
    }

    @Override
    public List<String> lockOverdue(Instant now) {
        return jdbc.sql("""
                        SELECT id::text FROM charge
                        WHERE status = 'PENDING' AND due_at <= :now
                        ORDER BY id
                        FOR UPDATE""")
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(String.class)
                .list();
    }

    @Override
    public void markUnpaid(Collection<String> chargeIds) {
        if (chargeIds.isEmpty()) {
            return;
        }
        jdbc.sql("UPDATE charge SET status = 'UNPAID' WHERE id IN (:ids) AND status = 'PENDING'")
                .param("ids", chargeIds.stream().map(UUID::fromString).toList())
                .update();
    }
}

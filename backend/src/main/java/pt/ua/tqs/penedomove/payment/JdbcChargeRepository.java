package pt.ua.tqs.penedomove.payment;

import java.time.ZoneOffset;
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
}

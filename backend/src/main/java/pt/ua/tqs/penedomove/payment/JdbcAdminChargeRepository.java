package pt.ua.tqs.penedomove.payment;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAdminChargeRepository implements AdminChargeRepository {

    private final JdbcClient jdbc;

    JdbcAdminChargeRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public List<AdminCharge> list(ChargeStatus status) {
        return jdbc.sql("""
                        SELECT ch.id, ch.kind, ch.amount, ch.status, ch.created_at, ch.paid_at,
                               a.name AS user_name, a.email AS user_email, v.code AS vehicle, cl.name AS client_name
                        FROM charge ch
                        JOIN account a ON a.id = ch.account_id
                        LEFT JOIN trip t ON t.id = ch.trip_id
                        LEFT JOIN booking b ON b.id = ch.booking_id
                        LEFT JOIN maintenance_ticket mt ON mt.id = ch.ticket_id
                        LEFT JOIN vehicle v ON v.id = coalesce(t.vehicle_id, b.vehicle_id, mt.vehicle_id)
                        LEFT JOIN client cl ON cl.id = v.client_id
                        WHERE CAST(:status AS text) IS NULL OR ch.status = CAST(:status AS text)
                        ORDER BY coalesce(ch.paid_at, ch.created_at) DESC, ch.id
                        LIMIT 200""")
                .param("status", status == null ? null : status.name(), Types.VARCHAR)
                .query((rs, row) -> new AdminCharge(
                        rs.getString("id"),
                        ChargeKind.valueOf(rs.getString("kind")),
                        rs.getBigDecimal("amount"),
                        ChargeStatus.valueOf(rs.getString("status")),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("paid_at", OffsetDateTime.class) == null
                                ? null
                                : rs.getObject("paid_at", OffsetDateTime.class).toInstant(),
                        rs.getString("user_name"),
                        rs.getString("user_email"),
                        rs.getString("vehicle"),
                        rs.getString("client_name")))
                .list();
    }
}

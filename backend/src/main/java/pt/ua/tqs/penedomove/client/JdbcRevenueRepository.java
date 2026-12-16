package pt.ua.tqs.penedomove.client;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeStatus;

@Repository
class JdbcRevenueRepository implements RevenueRepository {

    private final JdbcClient jdbc;

    JdbcRevenueRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<ClientRevenue.Paid> paid(String clientId, Instant start, Instant end) {
        return jdbc.sql("""
                        SELECT c.commission_pct, count(r.charge_id) AS charges,
                               coalesce(sum(r.gross), 0.00) AS gross,
                               coalesce(sum(r.commission_amount), 0.00) AS commission,
                               coalesce(sum(r.client_net), 0.00) AS net
                        FROM client c
                        LEFT JOIN revenue_share r ON r.client_id = c.id AND r.reversed_at IS NULL
                            AND r.recorded_at >= :start AND r.recorded_at < :end
                        WHERE c.id = :client
                        GROUP BY c.id""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new ClientRevenue.Paid(
                        rs.getBigDecimal("commission_pct"),
                        rs.getLong("charges"),
                        rs.getBigDecimal("gross"),
                        rs.getBigDecimal("commission"),
                        rs.getBigDecimal("net")))
                .optional();
    }

    @Override
    public List<ClientRevenue.UnpaidCharge> unpaid(String clientId, Instant start, Instant end) {
        return jdbc.sql("""
                        SELECT ch.id, ch.kind, v.code AS vehicle, ch.created_at, ch.amount, ch.status
                        FROM charge ch
                        LEFT JOIN trip t ON t.id = ch.trip_id
                        LEFT JOIN booking b ON b.id = ch.booking_id
                        JOIN vehicle v ON v.id = coalesce(t.vehicle_id, b.vehicle_id)
                        WHERE v.client_id = :client
                          AND ch.kind IN ('TRIP', 'NO_SHOW') AND ch.status IN ('PENDING', 'UNPAID')
                          AND ch.created_at >= :start AND ch.created_at < :end
                        ORDER BY ch.created_at, ch.id""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new ClientRevenue.UnpaidCharge(
                        rs.getString("id"),
                        ChargeKind.valueOf(rs.getString("kind")),
                        rs.getString("vehicle"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getBigDecimal("amount"),
                        ChargeStatus.valueOf(rs.getString("status"))))
                .list();
    }
}

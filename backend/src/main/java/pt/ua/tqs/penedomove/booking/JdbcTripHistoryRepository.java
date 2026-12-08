package pt.ua.tqs.penedomove.booking;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@Repository
class JdbcTripHistoryRepository implements TripHistoryRepository {

    private final JdbcClient jdbc;

    JdbcTripHistoryRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public List<TripHistory.PastTrip> endedTrips(String accountId, Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT t.id, t.started_at, t.ended_at, s.code AS start_hub, e.code AS end_hub, v.code AS vehicle,
                               v.type, t.billed_minutes, t.overtime_minutes, t.overtime_amount, t.final_amount
                        FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN hub s ON s.id = t.start_hub_id
                        JOIN hub e ON e.id = t.end_hub_id
                        WHERE t.account_id = :account AND t.status = 'ENDED'
                          AND t.started_at >= :from AND t.started_at < :to
                        ORDER BY t.started_at DESC, t.id""")
                .param("account", UUID.fromString(accountId))
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new TripHistory.PastTrip(
                        rs.getString("id"),
                        rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("ended_at", OffsetDateTime.class).toInstant(),
                        rs.getString("start_hub"),
                        rs.getString("end_hub"),
                        rs.getString("vehicle"),
                        VehicleType.valueOf(rs.getString("type")),
                        rs.getInt("billed_minutes"),
                        rs.getInt("overtime_minutes"),
                        rs.getBigDecimal("overtime_amount"),
                        rs.getBigDecimal("final_amount")))
                .list();
    }

    @Override
    public List<TripHistory.NoShowFee> noShowFees(String accountId, Instant from, Instant to) {
        return jdbc.sql("""
                        SELECT b.id, v.code AS vehicle, h.code AS hub, c.created_at, c.amount
                        FROM charge c
                        JOIN booking b ON b.id = c.booking_id
                        JOIN vehicle v ON v.id = b.vehicle_id
                        JOIN hub h ON h.id = b.hub_id
                        WHERE c.account_id = :account AND c.kind = 'NO_SHOW' AND c.status <> 'REFUNDED'
                          AND c.created_at >= :from AND c.created_at < :to
                        ORDER BY c.created_at DESC, c.id""")
                .param("account", UUID.fromString(accountId))
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new TripHistory.NoShowFee(
                        rs.getString("id"),
                        rs.getString("vehicle"),
                        rs.getString("hub"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getBigDecimal("amount")))
                .list();
    }
}

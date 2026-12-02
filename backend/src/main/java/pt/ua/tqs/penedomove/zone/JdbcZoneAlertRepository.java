package pt.ua.tqs.penedomove.zone;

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
class JdbcZoneAlertRepository implements ZoneAlertRepository {

    private static final String ALERTS= """
            SELECT z.id, v.code, a.name AS user_name, a.email AS user_email, rz.name AS zone_name,
                   ST_Y(z.position) AS lat, ST_X(z.position) AS lon, z.reading_at, z.raised_at, z.status,
                   z.closed_at, z.close_reason, c.email AS closed_by
            FROM zone_exit_alert z
            JOIN vehicle v ON v.id = z.vehicle_id
            JOIN account a ON a.id = z.account_id
            JOIN restricted_zone rz ON rz.id = z.zone_id
            LEFT JOIN account c ON c.id = z.closed_by
            """;

    private final JdbcClient jdbc;

    JdbcZoneAlertRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<ActiveTrip> activeTrip(String vehicleCode) {
        return jdbc.sql("""
                        SELECT t.id, t.account_id, v.client_id
                        FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = :code AND t.status = 'ACTIVE'""")
                .param("code", vehicleCode)
                .query((rs, row) -> new ActiveTrip(rs.getString("id"), rs.getString("account_id"), rs.getString("client_id")))
                .optional();
    }

    @Override
    public Optional<Episode> currentEpisode(String tripId) {
        return jdbc.sql("""
                        SELECT id, status
                        FROM zone_exit_alert
                        WHERE trip_id = :trip AND ended_at IS NULL
                        ORDER BY raised_at DESC
                        LIMIT 1""")
                .param("trip", UUID.fromString(tripId))
                .query((rs, row) -> new Episode(rs.getString("id"), ZoneAlertStatus.valueOf(rs.getString("status"))))
                .optional();
    }

    @Override
    public String open(NewZoneAlert alert) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO zone_exit_alert
                            (id, trip_id, vehicle_id, account_id, zone_id, position, reading_at, raised_at, status)
                        SELECT :id, :trip, v.id, :account, :zone, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326),
                               :readingAt, :raisedAt, 'OPEN'
                        FROM vehicle v
                        WHERE v.code = :vehicle""")
                .param("id", id)
                .param("trip", UUID.fromString(alert.tripId()))
                .param("account", UUID.fromString(alert.accountId()))
                .param("zone", UUID.fromString(alert.zoneId()))
                .param("lon", alert.lon())
                .param("lat", alert.lat())
                .param("readingAt", alert.readingAt().atOffset(ZoneOffset.UTC))
                .param("raisedAt", alert.raisedAt().atOffset(ZoneOffset.UTC))
                .param("vehicle", alert.vehicleCode())
                .update();
        return id.toString();
    }

    @Override
    public void updatePosition(String alertId, double lat, double lon, Instant readingAt) {
        jdbc.sql("""
                        UPDATE zone_exit_alert
                        SET position = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326), reading_at = :at
                        WHERE id = :id""")
                .param("lon", lon)
                .param("lat", lat)
                .param("at", readingAt.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(alertId))
                .update();
    }

    @Override
    public void endEpisode(String alertId, Instant at) {
        jdbc.sql("""
                        UPDATE zone_exit_alert
                        SET ended_at = CAST(:at AS timestamptz),
                            closed_at = CASE WHEN status = 'OPEN' THEN CAST(:at AS timestamptz) ELSE closed_at END,
                            close_reason = CASE WHEN status = 'OPEN' THEN 'RETURNED' ELSE close_reason END,
                            status = 'CLOSED'
                        WHERE id = :id""")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(alertId))
                .update();
    }

    @Override
    public void close(String alertId, String adminEmail, Instant at) {
        jdbc.sql("""
                        UPDATE zone_exit_alert
                        SET status = 'CLOSED', closed_at = :at, close_reason = 'ADMIN',
                            closed_by = (SELECT id FROM account WHERE email = :by)
                        WHERE id = :id""")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("by", adminEmail)
                .param("id", UUID.fromString(alertId))
                .update();
    }

    @Override
    public Optional<ZoneAlertView> find(String alertId) {
        return Uuids.parse(alertId)
                .flatMap(id -> jdbc.sql(ALERTS + "WHERE z.id = :id").param("id", id).query(this::alert).optional());
    }

    @Override
    public List<ZoneAlertView> list(ZoneAlertStatus status) {
        return jdbc.sql(ALERTS + "WHERE z.status = :status ORDER BY z.raised_at DESC")
                .param("status", status.name())
                .query(this::alert)
                .list();
    }

    private ZoneAlertView alert(ResultSet rs, int row) throws SQLException {
        var closedAt= rs.getObject("closed_at", OffsetDateTime.class);
        var closeReason= rs.getString("close_reason");
        return new ZoneAlertView(
                rs.getString("id"),
                rs.getString("code"),
                rs.getString("user_name"),
                rs.getString("user_email"),
                rs.getString("zone_name"),
                new Position(rs.getDouble("lat"), rs.getDouble("lon")),
                rs.getObject("reading_at", OffsetDateTime.class).toInstant(),
                rs.getObject("raised_at", OffsetDateTime.class).toInstant(),
                ZoneAlertStatus.valueOf(rs.getString("status")),
                closedAt == null ? null : closedAt.toInstant(),
                closeReason == null ? null : CloseReason.valueOf(closeReason),
                rs.getString("closed_by"));
    }
}

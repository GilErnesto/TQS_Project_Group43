package pt.ua.tqs.penedomove.booking;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@Repository
class JdbcRecurringBookingRepository implements RecurringBookingRepository {

    private static final String RECURRING= """
            SELECT r.id, r.account_id, a.email, h.code AS hub_code, r.vehicle_type, r.weekdays, r.local_time, r.time_zone,
                   r.status, coalesce(r.handled_until, r.consent_given_at) AS handled_until
            FROM recurring_booking r
            JOIN account a ON a.id = r.account_id
            JOIN hub h ON h.id = r.hub_id
            """;

    private final JdbcClient jdbc;

    JdbcRecurringBookingRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<RecurringBooking> add(String accountId, String hubCode, VehicleType vehicleType,
            WeeklySchedule schedule, Instant consentGivenAt) {
        var id= UUID.randomUUID();
        var added= jdbc.sql("""
                        INSERT INTO recurring_booking (id, account_id, hub_id, vehicle_type, weekdays, local_time, time_zone,
                                                       status, consent_given_at)
                        SELECT :id, :account, h.id, :type, :weekdays, :time, :zone, 'ACTIVE', :consent
                        FROM hub h WHERE h.code = :hub AND h.removed_at IS NULL""")
                .param("id", id)
                .param("account", UUID.fromString(accountId))
                .param("type", vehicleType == null ? null : vehicleType.name())
                .param("weekdays", schedule.weekdays())
                .param("time", schedule.time())
                .param("zone", schedule.zone().getId())
                .param("consent", consentGivenAt.atOffset(ZoneOffset.UTC))
                .param("hub", hubCode)
                .update();
        return added == 0 ? Optional.empty() : find(id.toString(), accountId);
    }

    @Override
    public List<RecurringBooking> listOf(String accountId) {
        return jdbc.sql(RECURRING + "WHERE r.account_id = :account AND r.status <> 'DELETED' ORDER BY r.created_at, r.id")
                .param("account", UUID.fromString(accountId))
                .query(this::toRecurring)
                .list();
    }

    @Override
    public Optional<RecurringBooking> find(String id, String accountId) {
        return Uuids.parse(id)
                .flatMap(uuid -> jdbc.sql(RECURRING + "WHERE r.id = :id AND r.account_id = :account AND r.status <> 'DELETED'")
                        .param("id", uuid)
                        .param("account", UUID.fromString(accountId))
                        .query(this::toRecurring)
                        .optional());
    }

    @Override
    public void setStatus(String id, RecurringStatus status, Instant handledUntil) {
        jdbc.sql("""
                        UPDATE recurring_booking
                        SET status = :status, handled_until = coalesce(CAST(:handled AS timestamptz), handled_until)
                        WHERE id = :id""")
                .param("status", status.name())
                .param("handled", handledUntil == null ? null : handledUntil.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(id))
                .update();
    }

    @Override
    public List<String> activeIds() {
        return jdbc.sql("SELECT id FROM recurring_booking WHERE status = 'ACTIVE' ORDER BY created_at, id")
                .query(String.class)
                .list();
    }

    @Override
    public Optional<RecurringBooking> lockIfActive(String id) {
        return jdbc.sql(RECURRING + "WHERE r.id = :id AND r.status = 'ACTIVE' FOR UPDATE OF r SKIP LOCKED")
                .param("id", UUID.fromString(id))
                .query(this::toRecurring)
                .optional();
    }

    @Override
    public void handledUntil(String id, Instant start) {
        jdbc.sql("UPDATE recurring_booking SET handled_until = :start WHERE id = :id")
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(id))
                .update();
    }

    @Override
    public List<String> availableAt(String hubCode, VehicleType type, int minimumBattery) {
        return jdbc.sql("""
                        SELECT v.code FROM vehicle v JOIN hub h ON h.id = v.hub_id
                        WHERE h.code = :hub AND h.removed_at IS NULL AND v.state = 'AVAILABLE'
                          AND v.battery_percent >= :battery
                          AND (CAST(:type AS text) IS NULL OR v.type = CAST(:type AS text))
                        ORDER BY v.battery_percent DESC, v.code""")
                .param("hub", hubCode)
                .param("battery", minimumBattery)
                .param("type", type == null ? null : type.name())
                .query(String.class)
                .list();
    }

    @Override
    public void link(String bookingId, String recurringBookingId) {
        jdbc.sql("UPDATE booking SET recurring_booking_id = :recurring WHERE id = :booking")
                .param("recurring", UUID.fromString(recurringBookingId))
                .param("booking", UUID.fromString(bookingId))
                .update();
    }

    private RecurringBooking toRecurring(ResultSet rs, int row) throws SQLException {
        var type= rs.getString("vehicle_type");
        return new RecurringBooking(
                rs.getString("id"),
                rs.getString("account_id"),
                rs.getString("email"),
                rs.getString("hub_code"),
                type == null ? null : VehicleType.valueOf(type),
                new WeeklySchedule(rs.getInt("weekdays"), rs.getObject("local_time", LocalTime.class),
                        ZoneId.of(rs.getString("time_zone"))),
                RecurringStatus.valueOf(rs.getString("status")),
                rs.getObject("handled_until", OffsetDateTime.class).toInstant());
    }
}

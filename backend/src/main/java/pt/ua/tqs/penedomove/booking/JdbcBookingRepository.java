package pt.ua.tqs.penedomove.booking;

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
import pt.ua.tqs.penedomove.vehicle.UserProfile;

@Repository
class JdbcBookingRepository implements BookingRepository {

    private static final String BOOKING= """
            SELECT b.id, b.account_id, v.code AS vehicle_code, h.code AS hub_code, b.rule_set_id, b.user_profile,
                   b.status, b.start_at, b.hold_until
            FROM booking b
            JOIN vehicle v ON v.id = b.vehicle_id
            JOIN hub h ON h.id = b.hub_id
            """;

    private static final String RULE_SET= """
            SELECT id, client_id, max_duration_min, overtime_rate_per_min, no_show_fee
            FROM rule_set
            """;

    private final JdbcClient jdbc;

    JdbcBookingRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<RuleSet> currentRuleSet(String clientId) {
        return Uuids.parse(clientId)
                .flatMap(id -> jdbc.sql(RULE_SET + "WHERE client_id = :client AND valid_to IS NULL")
                        .param("client", id)
                        .query(this::toRuleSet)
                        .optional());
    }

    @Override
    public Optional<RuleSet> ruleSet(String id) {
        return Uuids.parse(id)
                .flatMap(uuid -> jdbc.sql(RULE_SET + "WHERE id = :id").param("id", uuid).query(this::toRuleSet).optional());
    }

    @Override
    public void add(Booking booking) {
        jdbc.sql("""
                        INSERT INTO booking (id, account_id, vehicle_id, hub_id, rule_set_id, user_profile, status, start_at,
                                             hold_until, created_at)
                        SELECT :id, :account, v.id, h.id, :rules, :profile, :status, :bookedAt, :holdUntil, :bookedAt
                        FROM vehicle v, hub h
                        WHERE v.code = :vehicle AND h.code = :hub""")
                .param("id", UUID.fromString(booking.id()))
                .param("account", UUID.fromString(booking.accountId()))
                .param("rules", UUID.fromString(booking.ruleSetId()))
                .param("profile", booking.profile().name())
                .param("status", booking.status().name())
                .param("bookedAt", booking.bookedAt().atOffset(ZoneOffset.UTC))
                .param("holdUntil", booking.holdUntil().atOffset(ZoneOffset.UTC))
                .param("vehicle", booking.vehicleCode())
                .param("hub", booking.hubCode())
                .update();
    }

    @Override
    public Optional<Booking> activeOf(String accountId) {
        return Uuids.parse(accountId)
                .flatMap(id -> jdbc.sql(BOOKING + "WHERE b.account_id = :account AND b.status = 'ACTIVE'")
                        .param("account", id)
                        .query(this::toBooking)
                        .optional());
    }

    @Override
    public Optional<Booking> activeForVehicle(String vehicleCode) {
        return jdbc.sql(BOOKING + "WHERE v.code = :code AND b.status = 'ACTIVE'")
                .param("code", vehicleCode)
                .query(this::toBooking)
                .optional();
    }

    @Override
    public Optional<Booking> lockIfActive(String id) {
        return Uuids.parse(id)
                .flatMap(uuid -> jdbc.sql(BOOKING + "WHERE b.id = :id AND b.status = 'ACTIVE' FOR UPDATE OF b")
                        .param("id", uuid)
                        .query(this::toBooking)
                        .optional());
    }

    @Override
    public List<Booking> holdEndedBy(Instant at) {
        return jdbc.sql(BOOKING + "WHERE b.status = 'ACTIVE' AND b.hold_until <= :at ORDER BY b.hold_until")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .query(this::toBooking)
                .list();
    }

    @Override
    public void close(String id, BookingStatus status, Instant at) {
        jdbc.sql("""
                        UPDATE booking
                        SET status = :status,
                            cancelled_at = CASE WHEN CAST(:status AS text) = 'CANCELLED' THEN CAST(:at AS timestamptz)
                                                ELSE cancelled_at END,
                            version = version + 1
                        WHERE id = :id AND status = 'ACTIVE'""")
                .param("status", status.name())
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(id))
                .update();
    }

    @Override
    public boolean hasActiveTrip(String accountId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM trip WHERE account_id = :account AND status = 'ACTIVE')")
                .param("account", UUID.fromString(accountId))
                .query(Boolean.class)
                .single();
    }

    private RuleSet toRuleSet(ResultSet rs, int row) throws SQLException {
        return new RuleSet(
                rs.getString("id"),
                rs.getString("client_id"),
                rs.getInt("max_duration_min"),
                rs.getBigDecimal("overtime_rate_per_min"),
                rs.getBigDecimal("no_show_fee"));
    }

    private Booking toBooking(ResultSet rs, int row) throws SQLException {
        return new Booking(
                rs.getString("id"),
                rs.getString("account_id"),
                rs.getString("vehicle_code"),
                rs.getString("hub_code"),
                rs.getString("rule_set_id"),
                UserProfile.valueOf(rs.getString("user_profile")),
                BookingStatus.valueOf(rs.getString("status")),
                rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                rs.getObject("hold_until", OffsetDateTime.class).toInstant());
    }
}

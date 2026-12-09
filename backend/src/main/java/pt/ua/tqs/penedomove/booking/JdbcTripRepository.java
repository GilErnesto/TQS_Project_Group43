package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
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
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@Repository
class JdbcTripRepository implements TripRepository {

    private static final String TRIP= """
            SELECT t.id, t.account_id, t.booking_id, v.code AS vehicle_code, t.rule_set_id, t.user_profile,
                   s.code AS start_hub, t.status, t.started_at, e.code AS end_hub, t.ended_at
            FROM trip t
            JOIN vehicle v ON v.id = t.vehicle_id
            JOIN hub s ON s.id = t.start_hub_id
            LEFT JOIN hub e ON e.id = t.end_hub_id
            """;

    private final JdbcClient jdbc;

    JdbcTripRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public void add(Trip trip) {
        jdbc.sql("""
                        INSERT INTO trip (id, account_id, vehicle_id, booking_id, rule_set_id, user_profile, start_hub_id,
                                          status, started_at)
                        SELECT :id, :account, v.id, :booking, :rules, :profile, h.id, 'ACTIVE', :startedAt
                        FROM vehicle v, hub h
                        WHERE v.code = :vehicle AND h.code = :hub""")
                .param("id", UUID.fromString(trip.id()))
                .param("account", UUID.fromString(trip.accountId()))
                .param("booking", Uuids.orNull(trip.bookingId()))
                .param("rules", UUID.fromString(trip.ruleSetId()))
                .param("profile", trip.profile().name())
                .param("startedAt", trip.startedAt().atOffset(ZoneOffset.UTC))
                .param("vehicle", trip.vehicleCode())
                .param("hub", trip.startHubCode())
                .update();
    }

    @Override
    public Optional<Trip> activeOf(String accountId) {
        return Uuids.parse(accountId)
                .flatMap(id -> jdbc.sql(TRIP + "WHERE t.account_id = :account AND t.status = 'ACTIVE'")
                        .param("account", id)
                        .query(this::toTrip)
                        .optional());
    }

    @Override
    public Optional<Trip> lockIfActive(String id) {
        return Uuids.parse(id)
                .flatMap(uuid -> jdbc.sql(TRIP + "WHERE t.id = :id AND t.status = 'ACTIVE' FOR UPDATE OF t")
                        .param("id", uuid)
                        .query(this::toTrip)
                        .optional());
    }

    @Override
    public void end(Trip trip) {
        var fare= trip.fare();
        jdbc.sql("""
                        UPDATE trip
                        SET status = 'ENDED', end_hub_id = (SELECT id FROM hub WHERE code = :hub), ended_at = :endedAt,
                            billed_minutes = :billed, overtime_minutes = :overtime, normal_amount = :normal,
                            overtime_amount = :extra, final_amount = :total, version = version + 1
                        WHERE id = :id AND status = 'ACTIVE'""")
                .param("hub", trip.endHubCode())
                .param("endedAt", trip.endedAt().atOffset(ZoneOffset.UTC))
                .param("billed", fare.billedMinutes())
                .param("overtime", fare.overtimeMinutes())
                .param("normal", fare.normalAmount())
                .param("extra", fare.overtimeAmount())
                .param("total", fare.finalAmount())
                .param("id", UUID.fromString(trip.id()))
                .update();
    }

    @Override
    public Optional<BigDecimal> tariff(String ruleSetId, VehicleType type, UserProfile profile) {
        return jdbc.sql("""
                        SELECT price_per_min FROM tariff
                        WHERE rule_set_id = :rules AND vehicle_type = :type AND user_profile = :profile""")
                .param("rules", UUID.fromString(ruleSetId))
                .param("type", type.name())
                .param("profile", profile.name())
                .query(BigDecimal.class)
                .optional();
    }

    @Override
    public List<TripReminder> toRemind(Instant by) {
        return jdbc.sql("""
                        SELECT t.id, t.account_id, v.code AS vehicle_code,
                               t.started_at + make_interval(mins => r.max_duration_min) AS maximum_at
                        FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN rule_set r ON r.id = t.rule_set_id
                        WHERE t.status = 'ACTIVE' AND t.reminded_at IS NULL
                          AND t.started_at + make_interval(mins => r.max_duration_min) <= :by""")
                .param("by", by.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new TripReminder(
                        rs.getString("id"),
                        rs.getString("account_id"),
                        rs.getString("vehicle_code"),
                        rs.getObject("maximum_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public void markReminded(String tripId, Instant at) {
        jdbc.sql("UPDATE trip SET reminded_at = :at WHERE id = :id")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(tripId))
                .update();
    }

    @Override
    public List<PastTrip> endedBetween(String accountId, Instant from, Instant to) {
        return Uuids.parse(accountId)
                .map(id -> jdbc.sql("""
                                SELECT t.id, v.code AS vehicle_code, s.code AS start_hub, e.code AS end_hub,
                                       t.started_at, t.ended_at, t.billed_minutes, t.overtime_amount, t.final_amount
                                FROM trip t
                                JOIN vehicle v ON v.id = t.vehicle_id
                                JOIN hub s ON s.id = t.start_hub_id
                                JOIN hub e ON e.id = t.end_hub_id
                                WHERE t.account_id = :account AND t.status = 'ENDED'
                                  AND t.started_at >= :from AND t.started_at < :to
                                ORDER BY t.started_at DESC""")
                        .param("account", id)
                        .param("from", from.atOffset(ZoneOffset.UTC))
                        .param("to", to.atOffset(ZoneOffset.UTC))
                        .query((rs, row) -> new PastTrip(
                                rs.getString("id"),
                                rs.getString("vehicle_code"),
                                rs.getString("start_hub"),
                                rs.getString("end_hub"),
                                rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                                rs.getObject("ended_at", OffsetDateTime.class).toInstant(),
                                rs.getInt("billed_minutes"),
                                amount(rs.getBigDecimal("overtime_amount")),
                                amount(rs.getBigDecimal("final_amount"))))
                        .list())
                .orElse(List.of());
    }

    private static BigDecimal amount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Trip toTrip(ResultSet rs, int row) throws SQLException {
        var endedAt= rs.getObject("ended_at", OffsetDateTime.class);
        return new Trip(
                rs.getString("id"),
                rs.getString("account_id"),
                rs.getString("booking_id"),
                rs.getString("vehicle_code"),
                rs.getString("rule_set_id"),
                UserProfile.valueOf(rs.getString("user_profile")),
                rs.getString("start_hub"),
                TripStatus.valueOf(rs.getString("status")),
                rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                rs.getString("end_hub"),
                endedAt == null ? null : endedAt.toInstant(),
                null);
    }
}

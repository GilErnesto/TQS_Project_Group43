package pt.ua.tqs.penedomove.testdata;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class Fixtures {

    public static final String DEMO_CLIENT= "11111111-1111-1111-1111-111111111111";
    public static final String OTHER_DEMO_CLIENT= "22222222-2222-2222-2222-222222222222";
    public static final String DEMO_HUB= "HUB-01";

    private final JdbcClient jdbc;

    public Fixtures(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    public static String uuid() {
        return UUID.randomUUID().toString();
    }

    public String client(String name) {
        var id= UUID.randomUUID();
        jdbc.sql("INSERT INTO client (id, name, type) VALUES (?, ?, 'MUNICIPALITY')").params(id, name).update();
        return id.toString();
    }

    public void permissions(String clientId, String... typeColonProfile) {
        var ruleSet= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO rule_set (id, client_id, overtime_rate_per_min, valid_from)
                VALUES (?, ?, 0.40, '2026-01-01T00:00:00Z')""")
                .params(ruleSet, UUID.fromString(clientId))
                .update();
        for (var permission : typeColonProfile) {
            var parts= permission.split(":");
            jdbc.sql("INSERT INTO vehicle_permission (rule_set_id, vehicle_type, user_profile) VALUES (?, ?, ?)")
                    .params(ruleSet, parts[0], parts[1])
                    .update();
        }
        // like the demo data: every type costs 0.15 € per minute for every profile
        jdbc.sql("""
                INSERT INTO tariff (rule_set_id, vehicle_type, user_profile, price_per_min)
                SELECT ?, t, p, 0.15
                FROM unnest(ARRAY['E_BIKE', 'E_SCOOTER']) AS t, unnest(ARRAY['TOURIST', 'RESIDENT']) AS p""")
                .params(ruleSet)
                .update();
    }

    /**
     * Replaces what a profile may use in the client's current rule set; the client must already have one.
     */
    public void onlyPermit(String clientId, String userProfile, String... vehicleTypes) {
        var currentRuleSet= jdbc.sql("SELECT id FROM rule_set WHERE client_id = ? AND valid_to IS NULL")
                .params(UUID.fromString(clientId))
                .query(UUID.class)
                .single();
        jdbc.sql("DELETE FROM vehicle_permission WHERE rule_set_id = ? AND user_profile = ?")
                .params(currentRuleSet, userProfile)
                .update();
        for (var type : vehicleTypes) {
            jdbc.sql("INSERT INTO vehicle_permission (rule_set_id, vehicle_type, user_profile) VALUES (?, ?, ?)")
                    .params(currentRuleSet, type, userProfile)
                    .update();
        }
    }

    public String vehicle() {
        return vehicle(DEMO_CLIENT, DEMO_HUB, "E_BIKE", "AVAILABLE");
    }

    public String vehicle(String clientId, String hubCode, String type, String state) {
        var code= "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        jdbc.sql("""
                INSERT INTO vehicle (id, code, client_id, hub_id, type, state, battery_percent)
                SELECT ?, ?, ?, h.id, ?, ?, 100 FROM hub h WHERE h.code = ?""")
                .params(UUID.randomUUID(), code, UUID.fromString(clientId), type, state, hubCode)
                .update();
        return code;
    }

    public String hub(String clientId, int capacity) {
        return hub(clientId, capacity, 40.6405, -8.6538);
    }

    public void trip(String vehicleCode, String startHubCode, String endHubCode, Instant startedAt, Instant endedAt) {
        var account= rider();
        var ruleSet= pastRuleSetOf(vehicleCode);
        jdbc.sql("""
                INSERT INTO trip (id, account_id, vehicle_id, rule_set_id, user_profile, start_hub_id, end_hub_id,
                                  status, started_at, ended_at)
                SELECT ?, ?, v.id, ?, 'TOURIST', s.id, e.id, ?, CAST(? AS timestamptz), CAST(? AS timestamptz)
                FROM vehicle v
                JOIN hub s ON s.code = ?
                LEFT JOIN hub e ON e.code = ?
                WHERE v.code = ?""")
                .params(UUID.randomUUID(), account, ruleSet, endedAt == null ? "ACTIVE" : "ENDED",
                        Timestamp.from(startedAt), endedAt == null ? null : Timestamp.from(endedAt),
                        startHubCode, endHubCode, vehicleCode)
                .update();
    }

    public void lastReading(String vehicleCode, Instant at) {
        jdbc.sql("UPDATE vehicle SET last_reading_at = ? WHERE code = ?").params(Timestamp.from(at), vehicleCode).update();
    }

    public void removeHub(String hubCode, Instant at) {
        jdbc.sql("UPDATE hub SET removed_at = ? WHERE code = ?").params(Timestamp.from(at), hubCode).update();
    }

    public String zone(String clientId, String name, double minLon, double minLat, double maxLon, double maxLat) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO restricted_zone (id, client_id, name, area)
                VALUES (?, ?, ?, ST_Multi(ST_MakeEnvelope(?, ?, ?, ?, 4326)))""")
                .params(id, UUID.fromString(clientId), name, minLon, minLat, maxLon, maxLat)
                .update();
        return id.toString();
    }

    public String user() {
        return rider().toString();
    }

    public String endedTrip(String vehicleCode, String hubCode, String accountId, Instant startedAt, Instant endedAt) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO trip (id, account_id, vehicle_id, rule_set_id, user_profile, start_hub_id, end_hub_id, status,
                                  started_at, ended_at)
                SELECT ?, ?, v.id, ?, 'TOURIST', h.id, h.id, 'ENDED', CAST(? AS timestamptz), CAST(? AS timestamptz)
                FROM vehicle v JOIN hub h ON h.code = ? WHERE v.code = ?""")
                .params(id, UUID.fromString(accountId), pastRuleSetOf(vehicleCode), Timestamp.from(startedAt),
                        Timestamp.from(endedAt), hubCode, vehicleCode)
                .update();
        return id.toString();
    }

    public String endedTrip(String vehicleCode, String startHubCode, String endHubCode, String accountId,
            Instant startedAt, Instant endedAt, int billedMinutes, BigDecimal overtimeAmount, BigDecimal finalAmount) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO trip (id, account_id, vehicle_id, rule_set_id, user_profile, start_hub_id, end_hub_id, status,
                                  started_at, ended_at, billed_minutes, overtime_minutes, normal_amount, overtime_amount,
                                  final_amount)
                SELECT ?, ?, v.id, ?, 'TOURIST', s.id, e.id, 'ENDED', CAST(? AS timestamptz), CAST(? AS timestamptz),
                       ?, 0, ? - ?, ?, ?
                FROM vehicle v JOIN hub s ON s.code = ? JOIN hub e ON e.code = ? WHERE v.code = ?""")
                .params(id, UUID.fromString(accountId), pastRuleSetOf(vehicleCode), Timestamp.from(startedAt),
                        Timestamp.from(endedAt), billedMinutes, finalAmount, overtimeAmount, overtimeAmount, finalAmount,
                        startHubCode, endHubCode, vehicleCode)
                .update();
        return id.toString();
    }

    public String startTrip(String vehicleCode, String hubCode, String accountId) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO trip (id, account_id, vehicle_id, rule_set_id, user_profile, start_hub_id, status, started_at)
                SELECT ?, ?, v.id, ?, 'TOURIST', h.id, 'ACTIVE', now()
                FROM vehicle v JOIN hub h ON h.code = ?
                WHERE v.code = ?""")
                .params(id, UUID.fromString(accountId), pastRuleSetOf(vehicleCode), hubCode, vehicleCode)
                .update();
        return id.toString();
    }

    public void booking(String vehicleCode, String hubCode, String status) {
        jdbc.sql("""
                INSERT INTO booking (id, account_id, vehicle_id, hub_id, rule_set_id, user_profile, status, start_at,
                                     hold_until)
                SELECT ?, ?, v.id, h.id, ?, 'TOURIST', ?, now(), now() + interval '20 minutes'
                FROM vehicle v JOIN hub h ON h.code = ?
                WHERE v.code = ?""")
                .params(UUID.randomUUID(), rider(), pastRuleSetOf(vehicleCode), status, hubCode, vehicleCode)
                .update();
    }

    private UUID rider() {
        var account= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, name, email, password_hash, role, status)
                VALUES (?, 'Rider', ?, 'hash', 'USER', 'ACTIVE')""")
                .params(account, account + "@rider.test")
                .update();
        return account;
    }

    private UUID pastRuleSetOf(String vehicleCode) {
        var ruleSet= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO rule_set (id, client_id, overtime_rate_per_min, valid_from, valid_to)
                SELECT ?, v.client_id, 0.40, '2020-01-01T00:00:00Z', '2020-01-02T00:00:00Z'
                FROM vehicle v WHERE v.code = ?""")
                .params(ruleSet, vehicleCode)
                .update();
        return ruleSet;
    }

    public String ticket(String vehicleCode) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO maintenance_ticket (id, vehicle_id, fault_code, severity, status, opened_at, sla_deadline)
                SELECT ?, v.id, 'MOTOR', 'BLOCKING', 'OPEN', now(), now() + interval '24 hours'
                FROM vehicle v WHERE v.code = ?""")
                .params(id, vehicleCode)
                .update();
        return id.toString();
    }

    public void ticket(String vehicleCode, Instant slaDeadline, Instant closedAt) {
        jdbc.sql("""
                INSERT INTO maintenance_ticket (id, vehicle_id, fault_code, severity, status, billing, opened_at,
                                                sla_deadline, closed_at)
                SELECT ?, v.id, 'MOTOR', 'BLOCKING', ?, ?, CAST(? AS timestamptz) - interval '24 hours',
                       CAST(? AS timestamptz), CAST(? AS timestamptz)
                FROM vehicle v WHERE v.code = ?""")
                .params(UUID.randomUUID(), closedAt == null ? "OPEN" : "CLOSED", closedAt == null ? null : "FREE",
                        Timestamp.from(slaDeadline),
                        Timestamp.from(slaDeadline), closedAt == null ? null : Timestamp.from(closedAt), vehicleCode)
                .update();
    }

    public void slaTargets(String clientId, double availabilityPct, double ticketsWithinSlaPct) {
        jdbc.sql("UPDATE client SET sla_availability_target_pct = ?, sla_ticket_target_pct = ? WHERE id = ?")
                .params(availabilityPct, ticketsWithinSlaPct, UUID.fromString(clientId))
                .update();
    }

    public void createdAt(String vehicleCode, Instant at) {
        jdbc.sql("UPDATE vehicle SET created_at = ? WHERE code = ?").params(Timestamp.from(at), vehicleCode).update();
    }

    public void stateChange(String vehicleCode, String from, String to, String hubCode, Instant at) {
        jdbc.sql("""
                INSERT INTO vehicle_state_change (vehicle_id, from_state, to_state, hub_id, cause, changed_at)
                SELECT v.id, ?, ?, (SELECT h.id FROM hub h WHERE h.code = ?), 'TELEMETRY', ?
                FROM vehicle v WHERE v.code = ?""")
                .params(from, to, hubCode, Timestamp.from(at), vehicleCode)
                .update();
    }

    public String hub(String clientId, int capacity, double lat, double lon) {
        var code= "IT-HUB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        jdbc.sql("""
                INSERT INTO hub (id, code, client_id, name, location, capacity)
                VALUES (?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326), ?)""")
                .params(UUID.randomUUID(), code, UUID.fromString(clientId), "Hub " + code, lon, lat, capacity)
                .update();
        return code;
    }

    /** An active technician account; returns its email, the name a logged in technician has. */
    public String technician() {
        var id= UUID.randomUUID();
        var email= "tech-" + id + "@penedomove.test";
        jdbc.sql("""
                INSERT INTO account (id, name, email, password_hash, role, status)
                VALUES (?, 'Technician', ?, 'hash', 'TECHNICIAN', 'ACTIVE')""")
                .params(id, email)
                .update();
        return email;
    }

    /** An account that can log in, with its id, email and name. */
    public record Staff(String id, String email, String name) {
    }

    /** An account with the given name, role (USER, CLIENT_MANAGER, TECHNICIAN, ADMIN) and status. */
    public Staff staff(String name, String role, String status) {
        var id= UUID.randomUUID();
        var email= role.toLowerCase(Locale.ROOT) + "-" + id + "@penedomove.test";
        jdbc.sql("""
                INSERT INTO account (id, name, email, password_hash, role, status, client_id)
                VALUES (?, ?, ?, 'hash', ?, ?, CASE WHEN ? = 'CLIENT_MANAGER' THEN CAST(? AS uuid) END)""")
                .params(id, name, email, role, status, role, DEMO_CLIENT)
                .update();
        return new Staff(id.toString(), email, name);
    }

    /** An active client manager of the given client. Returns their email. */
    public String manager(String clientId) {
        var id= UUID.randomUUID();
        var email= "manager-" + id + "@penedomove.test";
        jdbc.sql("""
                INSERT INTO account (id, name, email, password_hash, role, status, client_id)
                VALUES (?, 'Manager', ?, 'hash', 'CLIENT_MANAGER', 'ACTIVE', ?)""")
                .params(id, email, UUID.fromString(clientId))
                .update();
        return email;
    }

    /**
     * An OPEN ticket for the vehicle, at its hub, with the given severity and deadline; it was opened as long before the
     * deadline as the default SLA allows (24 h for BLOCKING, 72 h for MINOR). Returns its id.
     */
    public String openTicket(String vehicleCode, String severity, Instant slaDeadline) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO maintenance_ticket (id, vehicle_id, hub_id, fault_code, severity, status, opened_at,
                                                sla_deadline)
                SELECT ?, v.id, v.hub_id, 'BRAKE', ?, 'OPEN',
                       CAST(? AS timestamptz) - CASE ? WHEN 'MINOR' THEN interval '72 hours' ELSE interval '24 hours' END,
                       CAST(? AS timestamptz)
                FROM vehicle v WHERE v.code = ?""")
                .params(id, severity, Timestamp.from(slaDeadline), severity, Timestamp.from(slaDeadline), vehicleCode)
                .update();
        return id.toString();
    }

    public static String emailOf(String accountId) {
        return accountId + "@rider.test";
    }

    /** A card the payment sandbox charges with success. */
    public void paymentMethod(String accountId) {
        paymentMethod(accountId, "sim_pm_" + UUID.randomUUID());
    }

    /**
     * A card the payment sandbox accepted but whose charges it refuses (its test card 4000000000000341). It replaces
     * the account's active payment method, if any.
     */
    public void decliningPaymentMethod(String accountId) {
        jdbc.sql("UPDATE payment_method SET removed_at = now() WHERE account_id = ? AND removed_at IS NULL")
                .params(UUID.fromString(accountId))
                .update();
        paymentMethod(accountId, "sim_pm_decline_" + UUID.randomUUID());
    }

    private void paymentMethod(String accountId, String gatewayReference) {
        jdbc.sql("""
                INSERT INTO payment_method (id, account_id, type, gateway_reference, label)
                VALUES (?, ?, 'CARD', ?, 'Card ending in 4242')""")
                .params(UUID.randomUUID(), UUID.fromString(accountId), gatewayReference)
                .update();
    }

    public void battery(String vehicleCode, int percent) {
        jdbc.sql("UPDATE vehicle SET battery_percent = ? WHERE code = ?").params(percent, vehicleCode).update();
    }

    public void position(String vehicleCode, double lat, double lon) {
        jdbc.sql("UPDATE vehicle SET last_position = ST_SetSRID(ST_MakePoint(?, ?), 4326) WHERE code = ?")
                .params(lon, lat, vehicleCode)
                .update();
    }

    public void faultAlert(String vehicleCode, String faultCode, Instant readingAt) {
        jdbc.sql("""
                INSERT INTO fault_alert (id, vehicle_id, hub_id, fault_code, reading_at, status)
                SELECT ?, v.id, v.hub_id, ?, ?, 'OPEN' FROM vehicle v WHERE v.code = ?""")
                .params(UUID.randomUUID(), faultCode, Timestamp.from(readingAt), vehicleCode)
                .update();
    }

    /** An ended trip of the account, with its receipt; the rule set is a past one of the vehicle's client. */
    public String endedTrip(String accountId, String vehicleCode, String startHubCode, String endHubCode,
            Instant startedAt, int minutes, String finalAmount) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO trip (id, account_id, vehicle_id, rule_set_id, user_profile, start_hub_id, end_hub_id,
                                  status, started_at, ended_at, billed_minutes, overtime_minutes, normal_amount,
                                  overtime_amount, final_amount)
                SELECT ?, ?, v.id, ?, 'TOURIST', s.id, e.id, 'ENDED', ?, ?, ?, 0, CAST(? AS numeric), 0,
                       CAST(? AS numeric)
                FROM vehicle v JOIN hub s ON s.code = ? JOIN hub e ON e.code = ?
                WHERE v.code = ?""")
                .params(id, UUID.fromString(accountId), pastRuleSetOf(vehicleCode), Timestamp.from(startedAt),
                        Timestamp.from(startedAt.plusSeconds(minutes * 60L)), minutes, finalAmount, finalAmount,
                        startHubCode, endHubCode, vehicleCode)
                .update();
        return id.toString();
    }

    /** An expired booking of the account and its NO_SHOW charge, created at the given time. */
    public String noShowFee(String accountId, String vehicleCode, String hubCode, Instant chargedAt, String amount,
            String chargeStatus) {
        var booking= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO booking (id, account_id, vehicle_id, hub_id, rule_set_id, user_profile, status, start_at,
                                     hold_until)
                SELECT ?, ?, v.id, h.id, ?, 'TOURIST', 'EXPIRED', ?, ?
                FROM vehicle v JOIN hub h ON h.code = ?
                WHERE v.code = ?""")
                .params(booking, UUID.fromString(accountId), pastRuleSetOf(vehicleCode),
                        Timestamp.from(chargedAt.minusSeconds(20 * 60L)), Timestamp.from(chargedAt), hubCode, vehicleCode)
                .update();
        jdbc.sql("""
                INSERT INTO charge (id, account_id, kind, booking_id, amount, status, created_at, due_at)
                VALUES (?, ?, 'NO_SHOW', ?, CAST(? AS numeric), ?, ?, ?)""")
                .params(UUID.randomUUID(), UUID.fromString(accountId), booking, amount, chargeStatus,
                        Timestamp.from(chargedAt), Timestamp.from(chargedAt.plusSeconds(30 * 60L)))
                .update();
        return booking.toString();
    }

    /** A path along the given points (latitude, longitude, latitude, longitude, ...), as long as it measures on the map. */
    public String path(boolean approved, double slopePct, double... latLons) {
        var id= UUID.randomUUID();
        var line= new StringJoiner(", ", "LINESTRING(", ")");
        for (var i= 0; i < latLons.length; i+= 2) {
            line.add(latLons[i + 1] + " " + latLons[i]);
        }
        jdbc.sql("""
                INSERT INTO path_segment (id, geom, length_m, slope_pct, approved)
                SELECT ?, line, ST_Length(CAST(line AS geography)), ?, ?
                FROM (SELECT ST_GeomFromText(?, 4326) AS line) AS drawn""")
                .params(id, slopePct, approved, line.toString())
                .update();
        return id.toString();
    }

    public void pointOfInterest(String name, String kind, double lat, double lon) {
        jdbc.sql("""
                INSERT INTO point_of_interest (id, name, kind, location)
                VALUES (?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326))""")
                .params(UUID.randomUUID(), name, kind, lon, lat)
                .update();
    }

    /** Changes the maximum trip duration in the client's current rule set; the client must already have one. */
    public void maximumDuration(String clientId, int minutes) {
        jdbc.sql("UPDATE rule_set SET max_duration_min = ? WHERE client_id = ? AND valid_to IS NULL")
                .params(minutes, UUID.fromString(clientId))
                .update();
    }

    /** A TRIP charge for the trip; a paid one was paid when it was made. Returns its id. */
    public String tripCharge(String accountId, String tripId, Instant chargedAt, String amount, String status) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO charge (id, account_id, kind, trip_id, amount, status, created_at, due_at, paid_at)
                VALUES (?, ?, 'TRIP', ?, CAST(? AS numeric), ?, ?, ?, CAST(? AS timestamptz))""")
                .params(id, UUID.fromString(accountId), UUID.fromString(tripId), amount, status,
                        Timestamp.from(chargedAt), Timestamp.from(chargedAt.plusSeconds(30 * 60L)),
                        "PAID".equals(status) ? Timestamp.from(chargedAt) : null)
                .update();
        return id.toString();
    }

    /** The revenue recorded for a paid charge; {@code reversedAt} is null unless it was refunded. */
    public void revenueShare(String chargeId, String clientId, Instant recordedAt, String gross, String commission,
            Instant reversedAt) {
        jdbc.sql("""
                INSERT INTO revenue_share (charge_id, client_id, gross, commission_pct, commission_amount, client_net,
                                           recorded_at, reversed_at)
                VALUES (?, ?, CAST(? AS numeric), 10, CAST(? AS numeric), CAST(? AS numeric) - CAST(? AS numeric), ?,
                        CAST(? AS timestamptz))""")
                .params(UUID.fromString(chargeId), UUID.fromString(clientId), gross, commission, gross, commission,
                        Timestamp.from(recordedAt), reversedAt == null ? null : Timestamp.from(reversedAt))
                .update();
    }

    public void commission(String clientId, int pct) {
        jdbc.sql("UPDATE client SET commission_pct = ? WHERE id = ?").params(pct, UUID.fromString(clientId)).update();
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcVehicleRegistry implements VehicleRegistry {

    private static final String REGISTERED_VEHICLE= """
            SELECT v.code, v.type, v.model, v.client_id, h.code AS hub_code, v.state, v.battery_percent,
                   v.last_reading_at
            FROM vehicle v
            LEFT JOIN hub h ON h.id = v.hub_id
            WHERE v.code = :code""";

    private final JdbcClient jdbc;

    JdbcVehicleRegistry(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public boolean codeTaken(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM vehicle WHERE upper(code) = upper(:code))")
                .param("code", code)
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<HubSlot> lockHub(String hubCode) {
        return jdbc.sql("""
                        SELECT h.code, h.client_id, h.capacity,
                               (SELECT count(*) FROM vehicle v WHERE v.hub_id = h.id AND v.state <> 'RETIRED') AS vehicles
                        FROM hub h
                        WHERE h.code = :code AND h.removed_at IS NULL
                        FOR UPDATE""")
                .param("code", hubCode)
                .query((rs, row) -> new HubSlot(
                        rs.getString("code"), rs.getString("client_id"), rs.getInt("capacity"), rs.getLong("vehicles")))
                .optional();
    }

    @Override
    public void register(RegisteredVehicle vehicle) {
        jdbc.sql("""
                        INSERT INTO vehicle (id, code, client_id, hub_id, type, model, state, battery_percent)
                        SELECT :id, :code, :client, h.id, :type, :model, :state, :battery
                        FROM hub h
                        WHERE h.code = :hub""")
                .param("id", UUID.randomUUID())
                .param("code", vehicle.code())
                .param("client", UUID.fromString(vehicle.clientId()))
                .param("type", vehicle.type().name())
                .param("model", vehicle.model())
                .param("state", vehicle.state().name())
                .param("battery", vehicle.batteryPercent())
                .param("hub", vehicle.hubCode())
                .update();
    }

    @Override
    public Optional<RegisteredVehicle> find(String code) {
        return jdbc.sql(REGISTERED_VEHICLE).param("code", code).query(this::registered).optional();
    }

    @Override
    public List<FleetRow> fleet(FleetFilter filter) {
        var conditions= new ArrayList<String>();
        var params= new HashMap<String, Object>();
        if (!filter.states().isEmpty()) {
            conditions.add("v.state IN (:states)");
            params.put("states", filter.states().stream().map(Enum::name).toList());
        }
        if (!filter.types().isEmpty()) {
            conditions.add("v.type IN (:types)");
            params.put("types", filter.types().stream().map(Enum::name).toList());
        }
        if (!filter.hubCodes().isEmpty()) {
            conditions.add("upper(h.code) IN (:hubs)");
            params.put("hubs", filter.hubCodes().stream().map(code -> code.toUpperCase(Locale.ROOT)).toList());
        }
        if (!filter.clientIds().isEmpty()) {
            var clients= filter.clientIds().stream().map(Uuids::parse).flatMap(Optional::stream).toList();
            if (clients.isEmpty()) {
                return List.of();
            }
            conditions.add("v.client_id IN (:clients)");
            params.put("clients", clients);
        }
        var where= conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions) + "\n";
        return jdbc.sql("""
                        SELECT v.code, v.type, v.model, v.state, v.battery_percent, h.code AS hub_code, v.client_id,
                               c.name AS client_name, v.last_reading_at,
                               ST_Y(v.last_position) AS lat, ST_X(v.last_position) AS lon
                        FROM vehicle v
                        JOIN client c ON c.id = v.client_id
                        LEFT JOIN hub h ON h.id = v.hub_id
                        """ + where + "ORDER BY v.code COLLATE \"C\"")
                .params(params)
                .query((rs, row) -> {
                    var lastReading= rs.getObject("last_reading_at", OffsetDateTime.class);
                    return new FleetRow(
                            rs.getString("code"),
                            VehicleType.valueOf(rs.getString("type")),
                            rs.getString("model"),
                            VehicleState.valueOf(rs.getString("state")),
                            rs.getInt("battery_percent"),
                            rs.getString("hub_code"),
                            rs.getString("client_id"),
                            rs.getString("client_name"),
                            lastReading == null ? null : lastReading.toInstant(),
                            position(rs));
                })
                .list();
    }

    @Override
    public Optional<Location> lastPosition(String code) {
        return jdbc.sql("""
                        SELECT ST_Y(last_position) AS lat, ST_X(last_position) AS lon
                        FROM vehicle WHERE code = :code AND last_position IS NOT NULL""")
                .param("code", code)
                .query((rs, row) -> position(rs))
                .optional();
    }

    private static Location position(ResultSet rs) throws SQLException {
        var lat= rs.getObject("lat", Double.class);
        var lon= rs.getObject("lon", Double.class);
        return lat == null || lon == null ? null : new Location(lat, lon);
    }

    @Override
    public Optional<RegisteredVehicle> lock(String code) {
        return jdbc.sql(REGISTERED_VEHICLE + " FOR UPDATE OF v").param("code", code).query(this::registered).optional();
    }

    @Override
    public void changeState(String code, VehicleState state, Instant at) {
        jdbc.sql("""
                        UPDATE vehicle
                        SET state = :state,
                            retired_at = CASE WHEN CAST(:state AS text) = 'RETIRED' THEN CAST(:at AS timestamptz)
                                              ELSE retired_at END,
                            version = version + 1
                        WHERE code = :code""")
                .param("state", state.name())
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("code", code)
                .update();
    }

    @Override
    public void moveTo(String code, String hubCode, String clientId) {
        jdbc.sql("""
                        UPDATE vehicle
                        SET hub_id = (SELECT id FROM hub WHERE code = :hub), client_id = :client, version = version + 1
                        WHERE code = :code""")
                .param("hub", hubCode)
                .param("client", UUID.fromString(clientId))
                .param("code", code)
                .update();
    }

    @Override
    public void leaveHub(String code) {
        jdbc.sql("UPDATE vehicle SET hub_id = NULL, version = version + 1 WHERE code = :code").param("code", code).update();
    }

    @Override
    public void recordManualChange(
            String code, VehicleState from, VehicleState to, String hubCode, String changedBy, Instant at) {
        recordChange(code, from, to, hubCode, changedBy, StateChangeCause.MANUAL, at);
    }

    @Override
    public void recordChange(
            String code, VehicleState from, VehicleState to, String hubCode, String changedBy, StateChangeCause cause,
            Instant at) {
        jdbc.sql("""
                        INSERT INTO vehicle_state_change (vehicle_id, from_state, to_state, hub_id, cause, changed_by, changed_at)
                        SELECT v.id, :from, :to, (SELECT id FROM hub WHERE code = :hub), :cause,
                               (SELECT id FROM account WHERE email = :by), :at
                        FROM vehicle v
                        WHERE v.code = :code""")
                .param("cause", cause.name())
                .param("from", from.name())
                .param("to", to.name())
                .param("hub", hubCode)
                .param("by", changedBy)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("code", code)
                .update();
    }

    @Override
    public List<VehicleHistoryEntry> history(String code) {
        return jdbc.sql("""
                        SELECT c.from_state, c.to_state, h.code AS hub_code, c.cause, a.email, c.changed_at
                        FROM vehicle_state_change c
                        JOIN vehicle v ON v.id = c.vehicle_id
                        LEFT JOIN hub h ON h.id = c.hub_id
                        LEFT JOIN account a ON a.id = c.changed_by
                        WHERE v.code = :code
                        ORDER BY c.changed_at DESC, c.id DESC""")
                .param("code", code)
                .query((rs, row) -> new VehicleHistoryEntry(
                        VehicleState.valueOf(rs.getString("from_state")),
                        VehicleState.valueOf(rs.getString("to_state")),
                        rs.getString("hub_code"),
                        StateChangeCause.valueOf(rs.getString("cause")),
                        rs.getString("email"),
                        rs.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    private RegisteredVehicle registered(ResultSet rs, int row) throws SQLException {
        var lastReading= rs.getObject("last_reading_at", OffsetDateTime.class);
        return new RegisteredVehicle(
                rs.getString("code"),
                VehicleType.valueOf(rs.getString("type")),
                rs.getString("model"),
                rs.getString("client_id"),
                rs.getString("hub_code"),
                VehicleState.valueOf(rs.getString("state")),
                rs.getInt("battery_percent"),
                lastReading == null ? null : lastReading.toInstant());
    }
}

package pt.ua.tqs.penedomove.vehicle;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcVehicleRegistry implements VehicleRegistry {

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
        return jdbc.sql("""
                        SELECT v.code, v.type, v.model, v.client_id, h.code AS hub_code, v.state, v.battery_percent,
                               v.last_reading_at
                        FROM vehicle v
                        LEFT JOIN hub h ON h.id = v.hub_id
                        WHERE v.code = :code""")
                .param("code", code)
                .query((rs, row) -> {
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
                })
                .optional();
    }
}

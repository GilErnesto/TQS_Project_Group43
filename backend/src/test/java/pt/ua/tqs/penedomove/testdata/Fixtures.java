package pt.ua.tqs.penedomove.testdata;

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
    }

    public String vehicle() {
        var code= "IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        jdbc.sql("""
                INSERT INTO vehicle (id, code, client_id, hub_id, type, state, battery_percent)
                SELECT ?, ?, ?, h.id, 'E_BIKE', 'AVAILABLE', 100 FROM hub h WHERE h.code = 'HUB-01'""")
                .params(UUID.randomUUID(), code, UUID.fromString(DEMO_CLIENT))
                .update();
        return code;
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
}

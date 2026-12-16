package pt.ua.tqs.penedomove.maintenance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@Repository
class JdbcVehiclesInMaintenance implements VehiclesInMaintenance {

    private final JdbcClient jdbc;

    JdbcVehiclesInMaintenance(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public List<VehicleInMaintenance> all() {
        return jdbc.sql("""
                        SELECT v.code, v.type, h.code AS hub_code, v.last_reading_at,
                               ST_Y(COALESCE(v.last_position, h.location)) AS lat,
                               ST_X(COALESCE(v.last_position, h.location)) AS lon,
                               (SELECT a.fault_code FROM fault_alert a
                                WHERE a.vehicle_id = v.id AND a.status = 'OPEN'
                                ORDER BY a.reading_at DESC LIMIT 1) AS alert_fault_code
                        FROM vehicle v
                        LEFT JOIN hub h ON h.id = v.hub_id
                        WHERE v.state = 'MAINTENANCE'
                        ORDER BY v.code COLLATE "C\"""")
                .query(this::row)
                .list();
    }

    private VehicleInMaintenance row(ResultSet rs, int row) throws SQLException {
        var readAt= rs.getObject("last_reading_at", OffsetDateTime.class);
        return new VehicleInMaintenance(rs.getString("code"), VehicleType.valueOf(rs.getString("type")),
                rs.getString("hub_code"), rs.getObject("lat", Double.class), rs.getObject("lon", Double.class),
                readAt == null ? null : readAt.toInstant(), rs.getString("alert_fault_code"));
    }
}

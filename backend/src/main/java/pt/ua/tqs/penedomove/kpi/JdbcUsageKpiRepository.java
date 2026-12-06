package pt.ua.tqs.penedomove.kpi;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@Repository
class JdbcUsageKpiRepository implements UsageKpiRepository {

    private final JdbcClient jdbc;

    JdbcUsageKpiRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public List<HubUsage> byHub(String clientId, Instant start, Instant end) {
        return jdbc.sql("""
                        SELECT h.code, h.name, h.capacity, count(t.id) AS trips,
                               CAST(round(coalesce(sum(extract(epoch FROM t.ended_at - t.started_at)), 0)) AS bigint)
                                   AS seconds
                        FROM hub h
                        LEFT JOIN trip t ON t.start_hub_id = h.id
                            AND t.status = 'ENDED'
                            AND t.started_at >= :start AND t.started_at < :end
                            AND t.vehicle_id IN (SELECT v.id FROM vehicle v WHERE v.client_id = :client)
                        WHERE h.client_id = :client AND (h.removed_at IS NULL OR h.removed_at > :start)
                        GROUP BY h.id
                        ORDER BY h.code""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new HubUsage(
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getInt("capacity"),
                        rs.getLong("trips"),
                        rs.getLong("seconds")))
                .list();
    }

    @Override
    public List<VehicleTypeUsage> byVehicleType(String clientId, Instant start, Instant end) {
        return jdbc.sql("""
                        WITH fleet AS (
                            SELECT type, count(*) AS vehicles
                            FROM vehicle
                            WHERE client_id = :client AND state <> 'RETIRED'
                            GROUP BY type),
                        used AS (
                            SELECT v.type, count(*) AS trips,
                                   sum(extract(epoch FROM t.ended_at - t.started_at)) AS seconds
                            FROM trip t
                            JOIN vehicle v ON v.id = t.vehicle_id
                            WHERE v.client_id = :client AND t.status = 'ENDED'
                                AND t.started_at >= :start AND t.started_at < :end
                            GROUP BY v.type)
                        SELECT coalesce(f.type, u.type) AS type,
                               coalesce(f.vehicles, 0) AS vehicles,
                               coalesce(u.trips, 0) AS trips,
                               CAST(round(coalesce(u.seconds, 0)) AS bigint) AS seconds
                        FROM fleet f
                        FULL JOIN used u ON u.type = f.type
                        ORDER BY 1""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new VehicleTypeUsage(
                        VehicleType.valueOf(rs.getString("type")),
                        rs.getLong("vehicles"),
                        rs.getLong("trips"),
                        rs.getLong("seconds")))
                .list();
    }
}

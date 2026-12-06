package pt.ua.tqs.penedomove.vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcVehicleSearchRepository implements VehicleSearchRepository {

    private static final String DISTANCE= """
            ST_Distance(h.location::geography, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography)""";

    private final JdbcClient jdbc;

    JdbcVehicleSearchRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public List<AvailableVehicleRow> available(VehicleSearch search, int minimumBattery) {
        var conditions= new ArrayList<String>();
        var params= new HashMap<String, Object>();
        params.put("minimumBattery", minimumBattery);
        if (search.hubCode() != null) {
            conditions.add("AND upper(h.code) = upper(:hubCode)");
            params.put("hubCode", search.hubCode());
        }
        if (search.type() != null) {
            conditions.add("AND v.type = :type");
            params.put("type", search.type().name());
        }
        var distance= "CAST(NULL AS double precision)";
        var order= "";
        if (search.sortedByDistance()) {
            distance= DISTANCE;
            order= "distance_m, ";
            params.put("lat", search.origin().lat());
            params.put("lon", search.origin().lon());
        }
        return jdbc.sql("""
                        SELECT h.code AS hub_code, h.name AS hub_name, %s AS distance_m,
                               v.code, v.type, v.battery_percent, v.client_id
                        FROM vehicle v
                        JOIN hub h ON h.id = v.hub_id
                        JOIN client c ON c.id = v.client_id
                        WHERE v.state = 'AVAILABLE'
                          AND v.battery_percent >= :minimumBattery
                          AND h.removed_at IS NULL
                          AND c.removed_at IS NULL
                          %s
                        ORDER BY %sh.code COLLATE "C", v.battery_percent DESC, v.code COLLATE "C"
                        """.formatted(distance, String.join("\n  ", conditions), order))
                .params(params)
                .query((rs, row) -> {
                    var metres= rs.getObject("distance_m", Double.class);
                    return new AvailableVehicleRow(
                            rs.getString("hub_code"),
                            rs.getString("hub_name"),
                            metres == null ? null : Math.round(metres),
                            rs.getString("code"),
                            VehicleType.valueOf(rs.getString("type")),
                            rs.getInt("battery_percent"),
                            rs.getString("client_id"));
                })
                .list();
    }
}

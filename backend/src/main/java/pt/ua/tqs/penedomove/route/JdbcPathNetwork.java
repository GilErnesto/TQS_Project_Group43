package pt.ua.tqs.penedomove.route;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.hub.Location;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcPathNetwork implements PathNetwork {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final double besideMetres;

    JdbcPathNetwork(
            JdbcClient jdbc,
            JsonMapper json,
            @Value("${penedomove.route.point-beside-path-metres:100}") double besideMetres) {
        this.jdbc= jdbc;
        this.json= json;
        this.besideMetres= besideMetres;
    }

    @Override
    public List<PathSegment> approved() {
        var beside= pointsBesideApprovedPaths();
        return jdbc.sql("""
                        SELECT CAST(id AS text) AS id, ST_AsGeoJSON(geom) AS line, length_m, slope_pct
                        FROM path_segment
                        WHERE approved
                        ORDER BY id""")
                .query((rs, row) -> new PathSegment(
                        rs.getString("id"),
                        line(rs.getString("line")),
                        rs.getDouble("length_m"),
                        rs.getDouble("slope_pct"),
                        beside.getOrDefault(rs.getString("id"), List.of())))
                .list();
    }

    /** By path, in the order they are met from its start. */
    private Map<String, List<PointOfInterest>> pointsBesideApprovedPaths() {
        var beside= new HashMap<String, List<PointOfInterest>>();
        jdbc.sql("""
                        SELECT CAST(s.id AS text) AS segment_id, p.name, p.kind,
                               ST_Y(p.location) AS lat, ST_X(p.location) AS lon
                        FROM path_segment s
                        JOIN point_of_interest p
                          ON ST_DWithin(CAST(s.geom AS geography), CAST(p.location AS geography), :metres)
                        WHERE s.approved
                        ORDER BY s.id, ST_LineLocatePoint(s.geom, p.location), p.name""")
                .param("metres", besideMetres)
                .query(rs -> {
                    beside.computeIfAbsent(rs.getString("segment_id"), id -> new ArrayList<>())
                            .add(new PointOfInterest(
                                    rs.getString("name"),
                                    PointKind.valueOf(rs.getString("kind")),
                                    rs.getDouble("lat"),
                                    rs.getDouble("lon")));
                });
        return beside;
    }

    /** GeoJSON writes each position as longitude, latitude. */
    private List<Location> line(String geoJson) {
        var points= new ArrayList<Location>();
        for (var position : json.readTree(geoJson).path("coordinates")) {
            points.add(new Location(position.path(1).asDouble(), position.path(0).asDouble()));
        }
        return List.copyOf(points);
    }
}

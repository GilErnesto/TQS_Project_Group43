package pt.ua.tqs.penedomove.zone;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcZoneRepository implements ZoneRepository {

    private static final String ACTIVE_ZONES= """
            SELECT id, client_id, name, ST_AsGeoJSON(area) AS area
            FROM restricted_zone
            WHERE removed_at IS NULL
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcZoneRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc= jdbc;
        this.json= json;
    }

    @Override
    public boolean validArea(String geoJson) {
        return jdbc.sql("SELECT valid_area(:area)").param("area", geoJson).query(Boolean.class).single();
    }

    @Override
    public void add(String id, String clientId, String name, String geoJson) {
        jdbc.sql("""
                        INSERT INTO restricted_zone (id, client_id, name, area)
                        VALUES (:id, :client, :name, ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:area), 4326)))""")
                .param("id", UUID.fromString(id))
                .param("client", UUID.fromString(clientId))
                .param("name", name)
                .param("area", geoJson)
                .update();
    }

    @Override
    public Optional<Zone> find(String id) {
        return Uuids.parse(id)
                .flatMap(uuid -> jdbc.sql(ACTIVE_ZONES + "AND id = :id").param("id", uuid).query(this::zone).optional());
    }

    @Override
    public List<Zone> findAll(String clientId) {
        if (clientId == null) {
            return jdbc.sql(ACTIVE_ZONES + "ORDER BY name").query(this::zone).list();
        }
        return Uuids.parse(clientId)
                .map(uuid -> jdbc.sql(ACTIVE_ZONES + "AND client_id = :client ORDER BY name")
                        .param("client", uuid)
                        .query(this::zone)
                        .list())
                .orElse(List.of());
    }

    @Override
    public void markRemoved(String id, Instant at) {
        jdbc.sql("UPDATE restricted_zone SET removed_at = :at WHERE id = :id AND removed_at IS NULL")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("id", UUID.fromString(id))
                .update();
    }

    @Override
    public ZoneCheck check(String clientId, double lat, double lon) {
        var client= Uuids.parse(clientId);
        if (client.isEmpty()) {
            return new ZoneCheck(false, false, null);
        }
        return jdbc.sql("""
                        WITH p AS (SELECT ST_SetSRID(ST_MakePoint(:lon, :lat), 4326) AS point),
                             z AS (SELECT id, area FROM restricted_zone WHERE client_id = :client AND removed_at IS NULL)
                        SELECT (SELECT count(*) FROM z) AS zones,
                               EXISTS (SELECT 1 FROM z, p WHERE ST_Covers(z.area, p.point)) AS inside,
                               (SELECT CAST(z.id AS text) FROM z, p ORDER BY ST_Distance(z.area, p.point) LIMIT 1)
                                   AS nearest""")
                .param("lon", lon)
                .param("lat", lat)
                .param("client", client.get())
                .query((rs, row) -> {
                    var inside= rs.getBoolean("inside");
                    return new ZoneCheck(rs.getLong("zones") > 0, inside, inside ? null : rs.getString("nearest"));
                })
                .single();
    }

    private Zone zone(ResultSet rs, int row) throws SQLException {
        return new Zone(rs.getString("id"), rs.getString("client_id"), rs.getString("name"), json.readTree(rs.getString("area")));
    }
}

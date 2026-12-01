package pt.ua.tqs.penedomove.hub;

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

@Repository
class JdbcHubRepository implements HubRepository {

    private static final String ACTIVE_HUBS= """
            SELECT h.code, h.client_id, h.name, ST_Y(h.location) AS lat, ST_X(h.location) AS lon, h.capacity,
                   (SELECT count(*) FROM vehicle v WHERE v.hub_id = h.id AND v.state <> 'RETIRED') AS vehicles
            FROM hub h
            WHERE h.removed_at IS NULL
            """;

    private final JdbcClient jdbc;

    JdbcHubRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public boolean codeTaken(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM hub WHERE upper(code) = upper(:code))")
                .param("code", code)
                .query(Boolean.class)
                .single();
    }

    @Override
    public void add(String code, String clientId, HubTerms terms) {
        jdbc.sql("""
                        INSERT INTO hub (id, code, client_id, name, location, capacity)
                        VALUES (:id, :code, :client, :name, ST_SetSRID(ST_MakePoint(:lon, :lat), 4326), :capacity)""")
                .param("id", UUID.randomUUID())
                .param("code", code)
                .param("client", UUID.fromString(clientId))
                .param("name", terms.name())
                .param("lat", terms.location().lat())
                .param("lon", terms.location().lon())
                .param("capacity", terms.capacity())
                .update();
    }

    @Override
    public Optional<Hub> find(String code) {
        return jdbc.sql(ACTIVE_HUBS + "AND h.code = :code").param("code", code).query(this::hub).optional();
    }

    @Override
    public List<Hub> findAll(String clientId) {
        if (clientId == null) {
            return jdbc.sql(ACTIVE_HUBS + "ORDER BY h.code").query(this::hub).list();
        }
        return Uuids.parse(clientId)
                .map(id -> jdbc.sql(ACTIVE_HUBS + "AND h.client_id = :client ORDER BY h.code")
                        .param("client", id)
                        .query(this::hub)
                        .list())
                .orElse(List.of());
    }

    @Override
    public Optional<Hub> lock(String code) {
        return jdbc.sql(ACTIVE_HUBS + "AND h.code = :code FOR UPDATE").param("code", code).query(this::hub).optional();
    }

    @Override
    public void update(String code, HubTerms terms) {
        jdbc.sql("""
                        UPDATE hub
                        SET name = :name, location = ST_SetSRID(ST_MakePoint(:lon, :lat), 4326), capacity = :capacity
                        WHERE code = :code AND removed_at IS NULL""")
                .param("name", terms.name())
                .param("lat", terms.location().lat())
                .param("lon", terms.location().lon())
                .param("capacity", terms.capacity())
                .param("code", code)
                .update();
    }

    @Override
    public boolean inUse(String code) {
        return jdbc.sql("""
                        SELECT EXISTS (
                                   SELECT 1 FROM vehicle v JOIN hub h ON h.id = v.hub_id
                                   WHERE h.code = :code AND v.state <> 'RETIRED')
                            OR EXISTS (
                                   SELECT 1 FROM booking b JOIN hub h ON h.id = b.hub_id
                                   WHERE h.code = :code AND b.status = 'ACTIVE')""")
                .param("code", code)
                .query(Boolean.class)
                .single();
    }

    @Override
    public void markRemoved(String code, Instant at) {
        jdbc.sql("UPDATE hub SET removed_at = :at WHERE code = :code AND removed_at IS NULL")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("code", code)
                .update();
    }

    private Hub hub(ResultSet rs, int row) throws SQLException {
        return new Hub(
                rs.getString("code"),
                rs.getString("client_id"),
                rs.getString("name"),
                new Location(rs.getDouble("lat"), rs.getDouble("lon")),
                rs.getInt("capacity"),
                rs.getLong("vehicles"));
    }
}

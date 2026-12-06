package pt.ua.tqs.penedomove.hub;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcHubChangeRepository implements HubChangeRepository {

    private static final String SELECT= """
            SELECT h.code, c.action, c.before_terms::text AS before_terms, c.after_terms::text AS after_terms,
                   a.email, c.changed_at
            FROM hub_change c
            JOIN hub h ON h.id = c.hub_id
            JOIN account a ON a.id = c.changed_by
            """;
    private static final String NEWEST_FIRST= " ORDER BY c.changed_at DESC";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcHubChangeRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc= jdbc;
        this.json= json;
    }

    @Override
    public void add(HubChange change) {
        jdbc.sql("""
                        INSERT INTO hub_change (id, hub_id, action, before_terms, after_terms, changed_by, changed_at)
                        VALUES (:id, (SELECT id FROM hub WHERE code = :hub), :action, CAST(:before AS jsonb),
                                CAST(:after AS jsonb), (SELECT id FROM account WHERE email = :by), :at)""")
                .param("id", UUID.randomUUID())
                .param("hub", change.hubCode())
                .param("action", change.action().name())
                .param("before", toJson(change.before()))
                .param("after", toJson(change.after()))
                .param("by", change.changedBy())
                .param("at", change.changedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<HubChange> list(String hubCode) {
        if (hubCode == null) {
            return jdbc.sql(SELECT + NEWEST_FIRST).query(this::change).list();
        }
        return jdbc.sql(SELECT + "WHERE h.code = :hub" + NEWEST_FIRST).param("hub", hubCode).query(this::change).list();
    }

    private HubChange change(ResultSet rs, int row) throws SQLException {
        return new HubChange(
                rs.getString("code"),
                HubChangeAction.valueOf(rs.getString("action")),
                fromJson(rs.getString("before_terms")),
                fromJson(rs.getString("after_terms")),
                rs.getString("email"),
                rs.getObject("changed_at", OffsetDateTime.class).toInstant());
    }

    private String toJson(HubTerms terms) {
        return terms == null ? null : json.writeValueAsString(terms);
    }

    private HubTerms fromJson(String terms) {
        return terms == null ? null : json.readValue(terms, HubTerms.class);
    }
}

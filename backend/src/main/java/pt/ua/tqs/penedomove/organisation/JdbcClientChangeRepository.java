package pt.ua.tqs.penedomove.organisation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcClientChangeRepository implements ClientChangeRepository {

    private static final String SELECT= """
            SELECT c.client_id, c.action, c.before_terms::text AS before_terms, c.after_terms::text AS after_terms,
                   a.email, c.changed_at
            FROM client_change c
            JOIN account a ON a.id = c.changed_by
            """;
    private static final String NEWEST_FIRST= " ORDER BY c.changed_at DESC";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcClientChangeRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc= jdbc;
        this.json= json;
    }

    @Override
    public void add(ClientChange change) {
        jdbc.sql("""
                        INSERT INTO client_change (id, client_id, action, before_terms, after_terms, changed_by, changed_at)
                        VALUES (:id, :client, :action, CAST(:before AS jsonb), CAST(:after AS jsonb),
                                (SELECT id FROM account WHERE email = :by), :at)""")
                .param("id", UUID.randomUUID())
                .param("client", UUID.fromString(change.clientId()))
                .param("action", change.action().name())
                .param("before", toJson(change.before()))
                .param("after", toJson(change.after()))
                .param("by", change.changedBy())
                .param("at", change.changedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<ClientChange> list(String clientId) {
        if (clientId == null) {
            return jdbc.sql(SELECT + NEWEST_FIRST).query(this::change).list();
        }
        return Uuids.parse(clientId)
                .map(id -> jdbc.sql(SELECT + "WHERE c.client_id = :client" + NEWEST_FIRST)
                        .param("client", id)
                        .query(this::change)
                        .list())
                .orElse(List.of());
    }

    private ClientChange change(ResultSet rs, int row) throws SQLException {
        return new ClientChange(
                rs.getString("client_id"),
                ClientChangeAction.valueOf(rs.getString("action")),
                fromJson(rs.getString("before_terms")),
                fromJson(rs.getString("after_terms")),
                rs.getString("email"),
                rs.getObject("changed_at", OffsetDateTime.class).toInstant());
    }

    private String toJson(ClientTerms terms) {
        return terms == null ? null : json.writeValueAsString(terms);
    }

    private ClientTerms fromJson(String terms) {
        return terms == null ? null : json.readValue(terms, ClientTerms.class);
    }
}

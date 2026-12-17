package pt.ua.tqs.penedomove.kpi;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSlaRepository implements SlaRepository {

    private final JdbcClient jdbc;

    JdbcSlaRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public SlaTargets targets(String clientId) {
        return jdbc.sql("SELECT sla_availability_target_pct, sla_ticket_target_pct FROM client WHERE id = :client")
                .param("client", UUID.fromString(clientId))
                .query((rs, row) -> new SlaTargets(
                        toDouble(rs.getBigDecimal("sla_availability_target_pct")),
                        toDouble(rs.getBigDecimal("sla_ticket_target_pct"))))
                .single();
    }

    @Override
    public List<HubAvailability> availability(String clientId, Instant start, Instant end) {
        var hubs= new LinkedHashMap<String, HubAvailability>();
        jdbc.sql("""
                        WITH changes AS (
                            SELECT c.vehicle_id, c.from_state, c.to_state, c.hub_id, c.changed_at,
                                   lead(c.changed_at) OVER w AS next_at,
                                   row_number() OVER w AS n
                            FROM vehicle_state_change c
                            JOIN vehicle v ON v.id = c.vehicle_id
                            WHERE v.client_id = :client
                            WINDOW w AS (PARTITION BY c.vehicle_id ORDER BY c.changed_at, c.id)),
                        spans AS (
                            SELECT to_state AS state, hub_id, changed_at AS span_from, next_at AS span_to
                            FROM changes
                            UNION ALL
                            SELECT coalesce(f.from_state, v.state), coalesce(f.hub_id, v.hub_id), v.created_at, f.changed_at
                            FROM vehicle v
                            LEFT JOIN changes f ON f.vehicle_id = v.id AND f.n = 1
                            WHERE v.client_id = :client),
                        available AS (
                            SELECT hub_id,
                                   range_agg(tstzrange(
                                       greatest(span_from, :start),
                                       least(coalesce(span_to, 'infinity'), :end))) AS ranges
                            FROM spans
                            WHERE state = 'AVAILABLE' AND hub_id IS NOT NULL
                                AND span_from < :end AND coalesce(span_to, 'infinity') > :start
                                AND coalesce(span_to, 'infinity') > span_from
                            GROUP BY hub_id)
                        SELECT h.code, h.name, lower(r) AS available_from, upper(r) AS available_to
                        FROM hub h
                        LEFT JOIN available a ON a.hub_id = h.id
                        LEFT JOIN LATERAL unnest(a.ranges) AS r ON true
                        WHERE h.client_id = :client AND (h.removed_at IS NULL OR h.removed_at > :start)
                        ORDER BY h.code, available_from""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query(rs -> {
                    var name= rs.getString("name");
                    var hub= hubs.computeIfAbsent(
                            rs.getString("code"), code -> new HubAvailability(code, name, new ArrayList<>()));
                    var from= rs.getObject("available_from", OffsetDateTime.class);
                    if (from != null) {
                        hub.available().add(new Interval(
                                from.toInstant(), rs.getObject("available_to", OffsetDateTime.class).toInstant()));
                    }
                });
        return hubs.values().stream()
                .map(hub -> new HubAvailability(hub.hubCode(), hub.hubName(), List.copyOf(hub.available())))
                .toList();
    }

    @Override
    public TicketCounts tickets(String clientId, Instant start, Instant end) {
        return jdbc.sql("""
                        SELECT count(*) AS due,
                               count(*) FILTER (WHERE t.closed_at IS NOT NULL AND t.closed_at <= t.sla_deadline)
                                   AS within_sla
                        FROM maintenance_ticket t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.client_id = :client AND t.sla_deadline >= :start AND t.sla_deadline < :end
                            AND NOT (t.closed_by_admin AND t.closed_at <= t.sla_deadline)""")
                .param("client", UUID.fromString(clientId))
                .param("start", start.atOffset(ZoneOffset.UTC))
                .param("end", end.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new TicketCounts(rs.getLong("due"), rs.getLong("within_sla")))
                .single();
    }

    private static Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}

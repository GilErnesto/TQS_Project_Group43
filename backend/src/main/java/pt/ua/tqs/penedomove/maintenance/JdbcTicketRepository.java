package pt.ua.tqs.penedomove.maintenance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;
import pt.ua.tqs.penedomove.vehicle.OpenTickets;

@Repository
class JdbcTicketRepository implements TicketRepository, OpenTickets {

    private static final String OPEN= "('OPEN', 'ASSIGNED')";
    /** A ticket with its client (through the vehicle, as the hub may be missing) and its technician, if any. */
    private static final String SUMMARY= """
            SELECT CAST(t.id AS text) AS id, v.code AS vehicle_code, h.code AS hub_code, c.name AS client_name,
                   t.fault_code, t.severity, t.status, t.opened_at, t.sla_deadline,
                   CAST(a.id AS text) AS assignee_id, a.name AS assignee_name
            FROM maintenance_ticket t
            JOIN vehicle v ON v.id = t.vehicle_id
            JOIN client c ON c.id = v.client_id
            LEFT JOIN hub h ON h.id = t.hub_id
            LEFT JOIN account a ON a.id = t.assignee_id""";

    private static final String CLIENT_TICKET= """
            SELECT CAST(t.id AS text) AS id, v.code AS vehicle_code, h.code AS hub_code, t.fault_code, t.severity,
                   t.status, t.opened_at, t.sla_deadline, t.closed_at, t.repair_notes, t.damage_cause,
                   CASE WHEN t.closed_at IS NULL THEN NULL ELSE t.closed_at <= t.sla_deadline END AS within_sla
            FROM maintenance_ticket t
            JOIN vehicle v ON v.id = t.vehicle_id
            LEFT JOIN hub h ON h.id = t.hub_id
            WHERE v.client_id = :client""";

    private final JdbcClient jdbc;

    JdbcTicketRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<String> openTicketOf(String vehicleCode) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text)
                        FROM maintenance_ticket t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = :code AND t.status IN """ + OPEN)
                .param("code", vehicleCode)
                .query(String.class)
                .optional();
    }

    @Override
    public boolean hasOpenTicket(String vehicleCode) {
        return openTicketOf(vehicleCode).isPresent();
    }

    @Override
    public void closeOpenTicket(String vehicleCode, String note, Instant at) {
        jdbc.sql("""
                        UPDATE maintenance_ticket t
                        SET status = 'CLOSED', closed_at = :at, repair_notes = :notes, billing = 'FREE',
                            closed_within_sla = CAST(:at AS timestamptz) <= t.sla_deadline, version = t.version + 1
                        FROM vehicle v
                        WHERE v.id = t.vehicle_id AND v.code = :code AND t.status IN """ + OPEN)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("notes", note)
                .param("code", vehicleCode)
                .update();
    }

    @Override
    public void add(MaintenanceTicket ticket, String openedBy) {
        try {
            jdbc.sql("""
                            INSERT INTO maintenance_ticket (id, vehicle_id, hub_id, fault_code, severity, status, opened_by,
                                                            opened_at, sla_deadline)
                            SELECT :id, v.id, (SELECT id FROM hub WHERE code = :hub), :fault, :severity, :status,
                                   (SELECT id FROM account WHERE email = :by), :opened, :deadline
                            FROM vehicle v
                            WHERE v.code = :vehicle""")
                    .param("id", UUID.fromString(ticket.id()))
                    .param("hub", ticket.hubCode())
                    .param("fault", ticket.faultCode())
                    .param("severity", ticket.severity().name())
                    .param("status", ticket.status().name())
                    .param("by", openedBy)
                    .param("opened", ticket.openedAt().atOffset(ZoneOffset.UTC))
                    .param("deadline", ticket.slaDeadline().atOffset(ZoneOffset.UTC))
                    .param("vehicle", ticket.vehicleCode())
                    .update();
        } catch (DuplicateKeyException e) {
            // maintenance_ticket_open_vehicle_idx: another request opened a ticket for this vehicle first
            throw new TicketConflictException("The vehicle already has an open ticket.");
        }
    }

    @Override
    public Optional<MaintenanceTicket> find(String id) {
        return Uuids.parse(id).flatMap(uuid -> jdbc.sql("""
                        SELECT t.id, v.code AS vehicle_code, h.code AS hub_code, t.fault_code, t.severity, t.status,
                               t.opened_at, t.sla_deadline
                        FROM maintenance_ticket t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        LEFT JOIN hub h ON h.id = t.hub_id
                        WHERE t.id = :id""")
                .param("id", uuid)
                .query(this::ticket)
                .optional());
    }

    @Override
    public List<TicketSummary> openTickets() {
        return jdbc.sql(SUMMARY + " WHERE t.status IN " + OPEN + " ORDER BY t.sla_deadline, t.id")
                .query(this::summaryRow)
                .list();
    }

    @Override
    public Optional<TicketSummary> summary(String id) {
        return Uuids.parse(id).flatMap(uuid -> jdbc.sql(SUMMARY + " WHERE t.id = :id")
                .param("id", uuid)
                .query(this::summaryRow)
                .optional());
    }

    @Override
    public Optional<LockedTicket> lock(String id) {
        return Uuids.parse(id).flatMap(uuid -> jdbc.sql("""
                        SELECT id, status, assignee_id FROM maintenance_ticket WHERE id = :id FOR UPDATE""")
                .param("id", uuid)
                .query((rs, row) -> new LockedTicket(rs.getString("id"), TicketStatus.valueOf(rs.getString("status")),
                        rs.getString("assignee_id")))
                .optional());
    }

    @Override
    public void assign(String ticketId, String fromTechnicianId, String toTechnicianId, String author, Instant at) {
        var ticket= UUID.fromString(ticketId);
        var to= UUID.fromString(toTechnicianId);
        jdbc.sql("""
                        UPDATE maintenance_ticket SET status = 'ASSIGNED', assignee_id = :to, version = version + 1
                        WHERE id = :id""")
                .param("to", to)
                .param("id", ticket)
                .update();
        jdbc.sql("""
                        INSERT INTO ticket_assignment (id, ticket_id, from_technician_id, to_technician_id, changed_by,
                                                       changed_at)
                        VALUES (:id, :ticket, :from, :to, (SELECT id FROM account WHERE email = :author), :at)""")
                .param("id", UUID.randomUUID())
                .param("ticket", ticket)
                .param("from", Uuids.orNull(fromTechnicianId), Types.OTHER)
                .param("to", to)
                .param("author", author)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void close(String ticketId, String repairNotes, String damageCause, Instant at, boolean withinSla) {
        jdbc.sql("""
                        UPDATE maintenance_ticket
                        SET status = 'CLOSED', closed_at = :at, repair_notes = :notes, damage_cause = :cause,
                            billing = 'FREE', closed_within_sla = :within, version = version + 1
                        WHERE id = :id""")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("notes", repairNotes)
                .param("cause", damageCause)
                .param("within", withinSla)
                .param("id", UUID.fromString(ticketId))
                .update();
    }

    @Override
    public Optional<ChargedTrip> lastTripBefore(String vehicleCode, Instant before) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) AS id, CAST(a.id AS text) AS user_id, a.name AS user_name,
                               t.started_at, t.ended_at
                        FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN account a ON a.id = t.account_id
                        WHERE v.code = :code AND t.started_at <= :before
                        ORDER BY t.started_at DESC, t.id
                        LIMIT 1""")
                .param("code", vehicleCode)
                .param("before", before.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> {
                    var ended= rs.getObject("ended_at", OffsetDateTime.class);
                    return new ChargedTrip(
                            rs.getString("id"),
                            new AccountRef(rs.getString("user_id"), rs.getString("user_name")),
                            rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                            ended == null ? null : ended.toInstant());
                })
                .optional();
    }

    @Override
    public void markBilling(String ticketId, Billing billing, String chargedTripId) {
        jdbc.sql("""
                        UPDATE maintenance_ticket SET billing = :billing, charged_trip_id = :trip, version = version + 1
                        WHERE id = :id""")
                .param("billing", billing.name())
                .param("trip", Uuids.orNull(chargedTripId), Types.OTHER)
                .param("id", UUID.fromString(ticketId))
                .update();
    }

    @Override
    public List<ClosedTicketView> closedTickets() {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) AS id, v.code AS vehicle_code, h.code AS hub_code, c.name AS client_name,
                               t.fault_code, t.severity, t.opened_at, t.closed_at, t.closed_at <= t.sla_deadline AS within_sla,
                               t.repair_notes, t.damage_cause, t.billing,
                               CAST(r.id AS text) AS trip_id, CAST(a.id AS text) AS user_id, a.name AS user_name,
                               r.started_at, r.ended_at
                        FROM maintenance_ticket t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN client c ON c.id = v.client_id
                        LEFT JOIN hub h ON h.id = t.hub_id
                        LEFT JOIN trip r ON r.id = t.charged_trip_id
                        LEFT JOIN account a ON a.id = r.account_id
                        WHERE t.status = 'CLOSED'
                        ORDER BY t.closed_at DESC, t.id""")
                .query((rs, row) -> new ClosedTicketView(
                        rs.getString("id"),
                        rs.getString("vehicle_code"),
                        rs.getString("hub_code"),
                        rs.getString("client_name"),
                        rs.getString("fault_code"),
                        Severity.valueOf(rs.getString("severity")),
                        rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("closed_at", OffsetDateTime.class).toInstant(),
                        rs.getBoolean("within_sla"),
                        rs.getString("repair_notes"),
                        rs.getString("damage_cause"),
                        Billing.valueOf(rs.getString("billing")),
                        chargedTrip(rs)))
                .list();
    }

    private static ChargedTrip chargedTrip(ResultSet rs) throws SQLException {
        var id= rs.getString("trip_id");
        if (id == null) {
            return null;
        }
        var ended= rs.getObject("ended_at", OffsetDateTime.class);
        return new ChargedTrip(id, new AccountRef(rs.getString("user_id"), rs.getString("user_name")),
                rs.getObject("started_at", OffsetDateTime.class).toInstant(), ended == null ? null : ended.toInstant());
    }

    @Override
    public List<TicketAssignment> assignments(String ticketId) {
        return Uuids.parse(ticketId).map(uuid -> jdbc.sql("""
                        SELECT CAST(f.id AS text) AS from_id, f.name AS from_name,
                               CAST(t.id AS text) AS to_id, t.name AS to_name,
                               CAST(b.id AS text) AS by_id, b.name AS by_name, c.changed_at
                        FROM ticket_assignment c
                        LEFT JOIN account f ON f.id = c.from_technician_id
                        JOIN account t ON t.id = c.to_technician_id
                        JOIN account b ON b.id = c.changed_by
                        WHERE c.ticket_id = :id
                        ORDER BY c.changed_at, c.id""")
                .param("id", uuid)
                .query((rs, row) -> new TicketAssignment(
                        account(rs, "from_id", "from_name"),
                        account(rs, "to_id", "to_name"),
                        account(rs, "by_id", "by_name"),
                        rs.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list()).orElse(List.of());
    }

    @Override
    public List<ClientTicket> clientTickets(String clientId, Set<TicketStatus> only) {
        return Uuids.parse(clientId).map(client -> {
            var statuses= only.stream().map(TicketStatus::name).toList();
            var query= CLIENT_TICKET + (statuses.isEmpty() ? "" : " AND t.status IN (:statuses)")
                    + " ORDER BY t.opened_at DESC, t.id";
            var statement= jdbc.sql(query).param("client", client);
            if (!statuses.isEmpty()) {
                statement= statement.param("statuses", statuses);
            }
            return statement.query((rs, row) -> clientTicket(rs)).list();
        }).orElse(List.of());
    }

    @Override
    public Optional<ClientTicketDetail> clientTicket(String clientId, String ticketId) {
        return Uuids.parse(clientId).flatMap(client -> Uuids.parse(ticketId).flatMap(ticket -> jdbc
                .sql(CLIENT_TICKET + " AND t.id = :id")
                .param("client", client)
                .param("id", ticket)
                .query((rs, row) -> {
                    var summary= clientTicket(rs);
                    return new ClientTicketDetail(summary.id(), summary.vehicleCode(), summary.hubCode(),
                            summary.faultCode(), summary.severity(), summary.status(), summary.openedAt(),
                            summary.slaDeadline(), summary.closedAt(), summary.closedWithinSla(),
                            rs.getString("repair_notes"), rs.getString("damage_cause"));
                })
                .optional()));
    }

    private static ClientTicket clientTicket(ResultSet rs) throws SQLException {
        var closed= rs.getObject("closed_at", OffsetDateTime.class);
        return new ClientTicket(
                rs.getString("id"),
                rs.getString("vehicle_code"),
                rs.getString("hub_code"),
                rs.getString("fault_code"),
                Severity.valueOf(rs.getString("severity")),
                TicketStatus.valueOf(rs.getString("status")),
                rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
                rs.getObject("sla_deadline", OffsetDateTime.class).toInstant(),
                closed == null ? null : closed.toInstant(),
                rs.getObject("within_sla", Boolean.class));
    }

    private TicketSummary summaryRow(ResultSet rs, int row) throws SQLException {
        return new TicketSummary(
                rs.getString("id"),
                rs.getString("vehicle_code"),
                rs.getString("hub_code"),
                rs.getString("client_name"),
                rs.getString("fault_code"),
                Severity.valueOf(rs.getString("severity")),
                TicketStatus.valueOf(rs.getString("status")),
                rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
                rs.getObject("sla_deadline", OffsetDateTime.class).toInstant(),
                account(rs, "assignee_id", "assignee_name"));
    }

    private static AccountRef account(ResultSet rs, String idColumn, String nameColumn) throws SQLException {
        var id= rs.getString(idColumn);
        return id == null ? null : new AccountRef(id, rs.getString(nameColumn));
    }

    private MaintenanceTicket ticket(ResultSet rs, int row) throws SQLException {
        return new MaintenanceTicket(
                rs.getString("id"),
                rs.getString("vehicle_code"),
                rs.getString("hub_code"),
                rs.getString("fault_code"),
                Severity.valueOf(rs.getString("severity")),
                TicketStatus.valueOf(rs.getString("status")),
                rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
                rs.getObject("sla_deadline", OffsetDateTime.class).toInstant());
    }
}

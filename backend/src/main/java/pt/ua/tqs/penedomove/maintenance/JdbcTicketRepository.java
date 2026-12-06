package pt.ua.tqs.penedomove.maintenance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;
import pt.ua.tqs.penedomove.vehicle.OpenTickets;

@Repository
class JdbcTicketRepository implements TicketRepository, OpenTickets {

    private static final String OPEN= "('OPEN', 'ASSIGNED')";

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

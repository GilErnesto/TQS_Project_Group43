package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcTicketRepositoryIT {

    private static final Instant OPENED= Instant.parse("2026-12-01T10:00:00.123456Z");

    @Autowired
    private JdbcTicketRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    private static MaintenanceTicket ticket(String vehicle, String hub, Severity severity) {
        return new MaintenanceTicket(UUID.randomUUID().toString(), vehicle, hub, "BRAKE", severity, TicketStatus.OPEN,
                OPENED, OPENED.plus(Duration.ofHours(24)));
    }

    private void insertOpenTicket(String vehicle, String status) {
        jdbc.sql("""
                INSERT INTO maintenance_ticket (id, vehicle_id, fault_code, severity, status, assignee_id, opened_at,
                                                sla_deadline)
                SELECT ?, v.id, 'MOTOR', 'MINOR', ?, (SELECT id FROM account WHERE email = ?), now(),
                       now() + interval '72 hours'
                FROM vehicle v WHERE v.code = ?""")
                .params(UUID.randomUUID(), status, fixtures.technician(), vehicle)
                .update();
    }

    @Test
    void storedTicketIsReadBackWithEveryField() {
        // Testa: add e find guardam e devolvem o ticket com todos os campos, em microssegundos.
        // Como: veículo no HUB-01; guarda um ticket BLOCKING aberto por um técnico e relê-o pelo id.
        // Espera: o ticket lido é igual ao guardado; opened_by aponta para a conta do técnico.
        var vehicle= fixtures.vehicle();
        var technician= fixtures.technician();
        var ticket= ticket(vehicle, Fixtures.DEMO_HUB, Severity.BLOCKING);

        repository.add(ticket, technician);

        assertThat(repository.find(ticket.id())).contains(ticket);
        var openedBy= jdbc.sql("""
                        SELECT a.email FROM maintenance_ticket t JOIN account a ON a.id = t.opened_by
                        WHERE t.id = CAST(? AS uuid)""")
                .params(ticket.id()).query(String.class).single();
        assertThat(openedBy).isEqualTo(technician);
    }

    @Test
    void ticketWithoutHubIsStoredWithoutHub() {
        // Testa: um ticket sem hub é aceite (hub_id é opcional).
        // Como: guarda um ticket MINOR com hubCode nulo.
        // Espera: o ticket lido tem hubCode nulo.
        var ticket= ticket(fixtures.vehicle(), null, Severity.MINOR);

        repository.add(ticket, fixtures.technician());

        assertThat(repository.find(ticket.id())).get().extracting(MaintenanceTicket::hubCode).isNull();
    }

    @Test
    void unknownOrMalformedIdIsEmpty() {
        // Testa: find com um id que não existe ou não é UUID.
        // Como: find de um UUID novo e de "not-a-uuid".
        // Espera: vazio nos dois casos, sem erro de SQL.
        assertThat(repository.find(UUID.randomUUID().toString())).isEmpty();
        assertThat(repository.find("not-a-uuid")).isEmpty();
    }

    @Test
    void openAndAssignedTicketsCountAsOpenAndClosedDoNot() {
        // Testa: openTicketOf e hasOpenTicket consideram OPEN e ASSIGNED, mas não CLOSED.
        // Como: três veículos, um com ticket CLOSED, um com ASSIGNED, um com OPEN guardado pelo repositório; um quarto sem tickets.
        // Espera: o fechado e o sem tickets não têm ticket aberto; o ASSIGNED e o OPEN têm, com o id certo para o OPEN.
        var closed= fixtures.vehicle();
        fixtures.ticket(closed, Instant.parse("2026-11-01T10:00:00Z"), Instant.parse("2026-11-01T09:00:00Z"));
        var assigned= fixtures.vehicle();
        insertOpenTicket(assigned, "ASSIGNED");
        var open= fixtures.vehicle();
        var ticket= ticket(open, Fixtures.DEMO_HUB, Severity.MINOR);
        repository.add(ticket, fixtures.technician());
        var none= fixtures.vehicle();

        assertThat(repository.openTicketOf(closed)).isEmpty();
        assertThat(repository.hasOpenTicket(closed)).isFalse();
        assertThat(repository.hasOpenTicket(assigned)).isTrue();
        assertThat(repository.openTicketOf(open)).contains(ticket.id());
        assertThat(repository.hasOpenTicket(open)).isTrue();
        assertThat(repository.hasOpenTicket(none)).isFalse();
    }

    @Test
    void secondOpenTicketForAVehicleIsAConflict() {
        // Testa: a guarda final do repositório quando a verificação prévia não chega (corrida entre pedidos).
        // Como: guarda dois tickets OPEN para o mesmo veículo pelo repositório.
        // Espera: o segundo dá TicketConflictException.
        var vehicle= fixtures.vehicle();
        repository.add(ticket(vehicle, Fixtures.DEMO_HUB, Severity.MINOR), fixtures.technician());

        assertThatThrownBy(() -> repository.add(ticket(vehicle, Fixtures.DEMO_HUB, Severity.BLOCKING), fixtures.technician()))
                .isInstanceOf(TicketConflictException.class)
                .hasMessage("The vehicle already has an open ticket.");
    }

    @Test
    void databaseAllowsOnlyOneOpenOrAssignedTicketPerVehicle() {
        // Testa: o índice único parcial da migração V8, diretamente na BD.
        // Como: um ticket ASSIGNED e depois um OPEN para o mesmo veículo, inseridos por SQL.
        // Espera: o segundo INSERT viola o índice.
        var vehicle= fixtures.vehicle();
        insertOpenTicket(vehicle, "ASSIGNED");

        assertThatThrownBy(() -> insertOpenTicket(vehicle, "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("maintenance_ticket_open_vehicle_idx");
    }

    @Test
    void closedTicketsDoNotBlockANewOne() {
        // Testa: o índice só abrange tickets OPEN ou ASSIGNED.
        // Como: dois tickets CLOSED e depois um OPEN no mesmo veículo.
        // Espera: o ticket aberto é aceite.
        var vehicle= fixtures.vehicle();
        fixtures.ticket(vehicle, Instant.parse("2026-11-01T10:00:00Z"), Instant.parse("2026-11-01T09:00:00Z"));
        fixtures.ticket(vehicle, Instant.parse("2026-11-02T10:00:00Z"), Instant.parse("2026-11-02T09:00:00Z"));
        var ticket= ticket(vehicle, Fixtures.DEMO_HUB, Severity.MINOR);

        repository.add(ticket, fixtures.technician());

        assertThat(repository.openTicketOf(vehicle)).contains(ticket.id());
    }
}

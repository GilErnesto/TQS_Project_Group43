package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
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

    private String admin() {
        return fixtures.staff("Rui", "ADMIN", "ACTIVE").email();
    }

    private List<TicketSummary> openOnlyAmong(String... ids) {
        var mine= List.of(ids);
        return repository.openTickets().stream().filter(t -> mine.contains(t.id())).toList();
    }

    @Test
    void openTicketsOfEveryClientAreOrderedByDeadlineWithoutClosedOnes() {
        // Testa: US10.2 AC1 na BD, a lista de tickets abertos de todos os clientes por prazo.
        // Como: dois clientes com um hub cada; tickets BLOCKING com prazo a -1 h (cliente B) e +3 h (A, atribuído), um MINOR a +10 h (B) aberto antes dos outros, e um CLOSED de A com o prazo mais cedo de todos.
        // Espera: só os três abertos, por prazo ascendente (não pela abertura, que poria o MINOR primeiro), com o nome do cliente, o hub e o técnico do atribuído; o CLOSED não aparece.
        var now= Instant.now();
        var clientA= fixtures.client("Penedo " + UUID.randomUUID());
        var clientB= fixtures.client("Sintra " + UUID.randomUUID());
        var hubA= fixtures.hub(clientA, 10);
        var hubB= fixtures.hub(clientB, 10);
        var closedVehicle= fixtures.vehicle(clientA, hubA, "E_BIKE", "AVAILABLE");
        fixtures.ticket(closedVehicle, now.minus(Duration.ofDays(30)), now.minus(Duration.ofDays(31)));
        var tenHours= fixtures.openTicket(fixtures.vehicle(clientB, hubB, "E_SCOOTER", "MAINTENANCE"), "MINOR", now.plus(Duration.ofHours(10)));
        var threeHoursVehicle= fixtures.vehicle(clientA, hubA, "E_SCOOTER", "MAINTENANCE");
        var threeHours= fixtures.openTicket(threeHoursVehicle, "BLOCKING", now.plus(Duration.ofHours(3)));
        var overdue= fixtures.openTicket(fixtures.vehicle(clientB, hubB, "E_BIKE", "MAINTENANCE"), "BLOCKING", now.minus(Duration.ofHours(1)));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        repository.assign(threeHours, null, ana.id(), admin(), now);
        var closed= jdbc.sql("SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?")
                .params(closedVehicle).query(String.class).single();

        var listed= openOnlyAmong(overdue, threeHours, tenHours, closed);

        assertThat(listed).extracting(TicketSummary::id).containsExactly(overdue, threeHours, tenHours);
        assertThat(listed).extracting(TicketSummary::clientName)
                .containsExactly(clientName(clientB), clientName(clientA), clientName(clientB));
        var assigned= listed.get(1);
        assertThat(assigned.vehicleCode()).isEqualTo(threeHoursVehicle);
        assertThat(assigned.hubCode()).isEqualTo(hubA);
        assertThat(assigned.status()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(assigned.assignee()).isEqualTo(new AccountRef(ana.id(), "Ana"));
        assertThat(listed.get(0).assignee()).isNull();
        assertThat(listed.get(0).status()).isEqualTo(TicketStatus.OPEN);
    }

    private String clientName(String clientId) {
        return jdbc.sql("SELECT name FROM client WHERE id = CAST(? AS uuid)").params(clientId).query(String.class).single();
    }

    @Test
    void ticketsWithTheSameDeadlineAreOrderedById() {
        // Testa: a ordem é estável quando dois tickets têm o mesmo prazo.
        // Como: dois tickets com o mesmo prazo.
        // Espera: ordenados pelo id.
        var deadline= Instant.parse("2031-01-01T00:00:00Z");
        var first= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", deadline);
        var second= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", deadline);

        assertThat(openOnlyAmong(first, second)).extracting(TicketSummary::id)
                .containsExactlyElementsOf(List.of(first, second).stream().sorted().toList());
    }

    @Test
    void summaryShowsATicketWhateverItsStatusAndUnknownIdsAreEmpty() {
        // Testa: summary lê um ticket pelo id, incluindo o deadline, e não falha com ids desconhecidos ou malformados.
        // Como: um ticket aberto no HUB-01 com prazo conhecido.
        // Espera: o summary com o veículo, o hub e o prazo; vazio para um UUID novo e para "x".
        var deadline= Instant.parse("2031-02-01T10:00:00.123456Z");
        var vehicle= fixtures.vehicle();
        var id= fixtures.openTicket(vehicle, "BLOCKING", deadline);

        assertThat(repository.summary(id)).get()
                .extracting(TicketSummary::vehicleCode, TicketSummary::hubCode, TicketSummary::slaDeadline)
                .containsExactly(vehicle, Fixtures.DEMO_HUB, deadline);
        assertThat(repository.summary(UUID.randomUUID().toString())).isEmpty();
        assertThat(repository.summary("x")).isEmpty();
    }

    @Test
    void lockReadsTheStatusAndTheAssignee() {
        // Testa: lock devolve o que a atribuição precisa de saber.
        // Como: um ticket OPEN, depois atribuído à Ana.
        // Espera: OPEN sem técnico; depois ASSIGNED com a Ana; vazio para ids desconhecidos ou malformados.
        var id= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        assertThat(repository.lock(id)).contains(new LockedTicket(id, TicketStatus.OPEN, null));

        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        repository.assign(id, null, ana.id(), admin(), Instant.now());

        assertThat(repository.lock(id)).contains(new LockedTicket(id, TicketStatus.ASSIGNED, ana.id()));
        assertThat(repository.lock(UUID.randomUUID().toString())).isEmpty();
        assertThat(repository.lock("x")).isEmpty();
    }

    @Test
    void everyAssignmentIsRecordedWithTheAuthorAndTheTimeInOrder() {
        // Testa: US10.2 AC3 na BD, cada mudança fica em ticket_assignment com o autor e a hora.
        // Como: o admin Rui atribui o ticket à Ana e depois passa-o ao Bruno, com horas conhecidas em microssegundos.
        // Espera: o ticket fica ASSIGNED ao Bruno; o histórico tem as duas mudanças por ordem, de ninguém para a Ana e da Ana para o Bruno, ambas pelo Rui, às horas dadas.
        var id= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        var rui= fixtures.staff("Rui", "ADMIN", "ACTIVE");
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var bruno= fixtures.staff("Bruno", "TECHNICIAN", "ACTIVE");
        var first= Instant.parse("2026-12-06T09:00:00.000001Z");
        var second= Instant.parse("2026-12-06T09:30:00.123456Z");

        repository.assign(id, null, ana.id(), rui.email(), first);
        repository.assign(id, ana.id(), bruno.id(), rui.email(), second);

        var ruiRef= new AccountRef(rui.id(), "Rui");
        var anaRef= new AccountRef(ana.id(), "Ana");
        assertThat(repository.assignments(id)).containsExactly(
                new TicketAssignment(null, anaRef, ruiRef, first),
                new TicketAssignment(anaRef, new AccountRef(bruno.id(), "Bruno"), ruiRef, second));
        assertThat(repository.lock(id)).contains(new LockedTicket(id, TicketStatus.ASSIGNED, bruno.id()));
    }

    @Test
    void ticketWithoutChangesHasAnEmptyHistory() {
        // Testa: um ticket nunca atribuído não tem histórico.
        // Como: um ticket OPEN novo.
        // Espera: lista vazia.
        var id= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));

        assertThat(repository.assignments(id)).isEmpty();
    }
}

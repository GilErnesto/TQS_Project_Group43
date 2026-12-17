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

    @Test
    void closedTicketKeepsWhatWasRecordedAndStopsBeingOpen() {
        // Testa: US10.4 AC1 e AC3 na BD, o fecho grava o que foi reparado, a causa, a hora e se foi dentro do prazo.
        // Como: ticket atribuído à Ana, fechado com hora em microssegundos, dentro do prazo; depois abre-se outro ticket no mesmo veículo.
        // Espera: CLOSED, textos, closed_within_sla true, billing FREE, técnico mantido; já não é aberto; o segundo ticket é aceite.
        var vehicle= fixtures.vehicle();
        var id= fixtures.openTicket(vehicle, "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        repository.assign(id, null, ana.id(), ana.email(), Instant.parse("2026-12-06T09:00:00Z"));
        var closedAt= Instant.parse("2026-12-06T10:00:00.123456Z");

        repository.close(id, "Replaced the brake pads", "Worn out by use", closedAt, true);

        var row= jdbc.sql("""
                        SELECT status, repair_notes, damage_cause, billing, closed_within_sla,
                               CAST(assignee_id AS text) AS assignee
                        FROM maintenance_ticket WHERE id = CAST(? AS uuid)""")
                .params(id).query().singleRow();
        assertThat(row).containsEntry("status", "CLOSED")
                .containsEntry("repair_notes", "Replaced the brake pads")
                .containsEntry("damage_cause", "Worn out by use")
                .containsEntry("billing", "FREE")
                .containsEntry("closed_within_sla", true)
                .containsEntry("assignee", ana.id());
        var storedAt= jdbc.sql("SELECT closed_at FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(id).query(java.time.OffsetDateTime.class).single();
        assertThat(storedAt.toInstant()).isEqualTo(closedAt);
        assertThat(repository.lock(id)).contains(new LockedTicket(id, TicketStatus.CLOSED, ana.id()));
        assertThat(repository.openTicketOf(vehicle)).isEmpty();
        assertThat(repository.openTickets()).extracting(TicketSummary::id).doesNotContain(id);
        repository.add(ticket(vehicle, Fixtures.DEMO_HUB, Severity.MINOR), fixtures.technician());
        assertThat(repository.openTicketOf(vehicle)).isPresent();
    }

    @Test
    void ticketClosedAfterItsDeadlineIsStoredAsNotWithinTheSla() {
        // Testa: AC3 na BD, o valor false também fica gravado.
        // Como: ticket fechado com closedWithinSla false.
        // Espera: closed_within_sla false.
        var id= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", Instant.parse("2026-12-06T08:00:00Z"));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        repository.assign(id, null, ana.id(), ana.email(), Instant.parse("2026-12-06T07:00:00Z"));

        repository.close(id, "Replaced the brake pads", "Misuse", Instant.parse("2026-12-06T10:00:00Z"), false);

        assertThat(jdbc.sql("SELECT closed_within_sla FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(id).query(Boolean.class).single()).isFalse();
    }

    @Test
    void ticketClosedByTheAdminIsMarkedAndHasNoSlaResult() {
        // Testa: o fecho pelo administrador fica marcado na BD e sem resultado de SLA; o da manutenção não é marcado.
        // Como: dois tickets dentro do prazo; closeOpenTicket fecha um e close fecha o outro.
        // Espera: o primeiro CLOSED com closed_by_admin true e closed_within_sla nulo; o segundo com false e true.
        var deadline= Instant.parse("2031-01-01T00:00:00Z");
        var closedAt= Instant.parse("2026-12-06T10:00:00Z");
        var vehicle= fixtures.vehicle();
        var byAdmin= fixtures.openTicket(vehicle, "BLOCKING", deadline);
        var byMaintenance= fixtures.openTicket(fixtures.vehicle(), "BLOCKING", deadline);

        repository.closeOpenTicket(vehicle, "Fechado pelo administrador", closedAt);
        repository.close(byMaintenance, "Replaced the brake pads", "Worn out by use", closedAt, true);

        var query= "SELECT status, closed_by_admin, closed_within_sla FROM maintenance_ticket WHERE id = CAST(? AS uuid)";
        assertThat(jdbc.sql(query).params(byAdmin).query().singleRow())
                .containsEntry("status", "CLOSED")
                .containsEntry("closed_by_admin", true)
                .containsEntry("closed_within_sla", null);
        assertThat(jdbc.sql(query).params(byMaintenance).query().singleRow())
                .containsEntry("status", "CLOSED")
                .containsEntry("closed_by_admin", false)
                .containsEntry("closed_within_sla", true);
    }

    private String tripIdStartedAt(String vehicle, Instant startedAt) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM trip t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ? AND t.started_at = CAST(? AS timestamptz)""")
                .params(vehicle, java.sql.Timestamp.from(startedAt)).query(String.class).single();
    }

    @Test
    void lastTripBeforeIsTheLatestOneStartedAtOrBeforeTheGivenTime() {
        // Testa: US10.5 AC2, a última viagem do veículo antes de o ticket abrir, com o utilizador dela.
        // Como: o veículo tem três viagens, a 1, 10 e 20 de novembro; pergunta-se por 15 de novembro e depois exatamente pelo início da terceira.
        // Espera: dia 15 dá a viagem do dia 10 com o seu utilizador e horas; o instante exato do dia 20 inclui essa viagem.
        var vehicle= fixtures.vehicle();
        var first= Instant.parse("2026-11-01T09:00:00Z");
        var second= Instant.parse("2026-11-10T09:00:00Z");
        var third= Instant.parse("2026-11-20T09:00:00Z");
        fixtures.trip(vehicle, Fixtures.DEMO_HUB, Fixtures.DEMO_HUB, first, first.plusSeconds(3600));
        fixtures.trip(vehicle, Fixtures.DEMO_HUB, Fixtures.DEMO_HUB, second, second.plusSeconds(3600));
        fixtures.trip(vehicle, Fixtures.DEMO_HUB, Fixtures.DEMO_HUB, third, third.plusSeconds(3600));

        var found= repository.lastTripBefore(vehicle, Instant.parse("2026-11-15T00:00:00Z")).orElseThrow();

        assertThat(found.id()).isEqualTo(tripIdStartedAt(vehicle, second));
        assertThat(found.startedAt()).isEqualTo(second);
        assertThat(found.endedAt()).isEqualTo(second.plusSeconds(3600));
        var riderName= jdbc.sql("""
                        SELECT a.name FROM trip t JOIN account a ON a.id = t.account_id WHERE t.id = CAST(? AS uuid)""")
                .params(found.id()).query(String.class).single();
        assertThat(found.user().name()).isEqualTo(riderName);
        assertThat(repository.lastTripBefore(vehicle, third).orElseThrow().startedAt()).isEqualTo(third);
    }

    @Test
    void lastTripBeforeIgnoresOtherVehiclesAndAnEmptyHistoryGivesNothing() {
        // Testa: só contam as viagens do próprio veículo.
        // Como: outro veículo tem uma viagem; o veículo pesquisado não tem nenhuma.
        // Espera: vazio.
        var other= fixtures.vehicle();
        var vehicle= fixtures.vehicle();
        var at= Instant.parse("2026-11-01T09:00:00Z");
        fixtures.trip(other, Fixtures.DEMO_HUB, Fixtures.DEMO_HUB, at, at.plusSeconds(3600));

        assertThat(repository.lastTripBefore(vehicle, Instant.parse("2026-12-01T00:00:00Z"))).isEmpty();
    }

    @Test
    void lastTripBeforeAlsoFindsATripThatHasNoEndYet() {
        // Testa: uma viagem ainda ativa tem endedAt nulo.
        // Como: viagem ACTIVE, sem fim, iniciada antes da hora pedida.
        // Espera: encontrada, com endedAt nulo.
        var vehicle= fixtures.vehicle();
        var at= Instant.parse("2026-11-01T09:00:00Z");
        fixtures.trip(vehicle, Fixtures.DEMO_HUB, null, at, null);

        assertThat(repository.lastTripBefore(vehicle, Instant.parse("2026-12-01T00:00:00Z")).orElseThrow().endedAt())
                .isNull();
    }

    @Test
    void markBillingLinksTheTripAndFreeingItClearsTheLink() {
        // Testa: US10.5 AC1 e AC2 na BD, o ticket fechado guarda grátis ou cobrado e a viagem ligada.
        // Como: ticket fechado (grátis por defeito) de um veículo com uma viagem; marca-se CHARGED com essa viagem e depois FREE sem viagem.
        // Espera: com CHARGED, billing e charged_trip_id apontam para a viagem; com FREE, charged_trip_id volta a nulo.
        var vehicle= fixtures.vehicle();
        var started= Instant.parse("2026-11-01T09:00:00Z");
        fixtures.trip(vehicle, Fixtures.DEMO_HUB, Fixtures.DEMO_HUB, started, started.plusSeconds(3600));
        fixtures.ticket(vehicle, Instant.parse("2026-11-05T09:00:00Z"), Instant.parse("2026-11-05T08:00:00Z"));
        var ticket= jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
        var trip= tripIdStartedAt(vehicle, started);

        repository.markBilling(ticket, Billing.CHARGED, trip);

        var charged= jdbc.sql("""
                        SELECT billing, CAST(charged_trip_id AS text) AS trip FROM maintenance_ticket
                        WHERE id = CAST(? AS uuid)""")
                .params(ticket).query().singleRow();
        assertThat(charged).containsEntry("billing", "CHARGED").containsEntry("trip", trip);

        repository.markBilling(ticket, Billing.FREE, null);

        var free= jdbc.sql("""
                        SELECT billing, charged_trip_id IS NULL AS no_trip FROM maintenance_ticket
                        WHERE id = CAST(? AS uuid)""")
                .params(ticket).query().singleRow();
        assertThat(free).containsEntry("billing", "FREE").containsEntry("no_trip", true);
    }

    private record Organisation(String clientId, String open, String closedInTime, String closedLate, String other) {
    }

    private Organisation organisationWithTickets() {
        var client= fixtures.client("Client tickets " + UUID.randomUUID());
        var hub= fixtures.hub(client, 10);
        var otherClient= fixtures.client("Client tickets other " + UUID.randomUUID());
        var otherHub= fixtures.hub(otherClient, 10);
        var open= fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        var inTime= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        var late= fixtures.vehicle(client, hub, "E_SCOOTER", "AVAILABLE");
        var other= fixtures.vehicle(otherClient, otherHub, "E_BIKE", "MAINTENANCE");
        fixtures.openTicket(open, "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        fixtures.ticket(inTime, Instant.parse("2026-11-05T09:00:00Z"), Instant.parse("2026-11-05T08:00:00Z"));
        fixtures.ticket(late, Instant.parse("2026-11-10T09:00:00Z"), Instant.parse("2026-11-10T10:00:00Z"));
        fixtures.openTicket(other, "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        return new Organisation(client, open, inTime, late, other);
    }

    private String ticketOf(String vehicle) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    @Test
    void clientTicketsAreOnlyThoseOfTheClientsVehiclesNewestFirstWithTheSlaResult() {
        // Testa: US10.6, a lista de tickets de uma organização, com estado, prazo e resultado do SLA.
        // Como: o cliente tem um ticket aberto, um fechado antes do prazo e outro depois; outro cliente tem um ticket aberto.
        // Espera: só os três do cliente, do aberto mais recentemente para trás; closedWithinSla é nulo, verdadeiro e falso; hub e prazo nos campos certos.
        var organisation= organisationWithTickets();

        var tickets= repository.clientTickets(organisation.clientId(), java.util.Set.of());

        assertThat(tickets).extracting(ClientTicket::vehicleCode)
                .containsExactly(organisation.open(), organisation.closedLate(), organisation.closedInTime());
        assertThat(tickets).extracting(ClientTicket::status)
                .containsExactly(TicketStatus.OPEN, TicketStatus.CLOSED, TicketStatus.CLOSED);
        assertThat(tickets).extracting(ClientTicket::closedWithinSla).containsExactly(null, false, true);
        assertThat(tickets.get(0).hubCode()).isNotNull();
        assertThat(tickets.get(0).closedAt()).isNull();
        assertThat(tickets.get(0).slaDeadline()).isEqualTo(Instant.parse("2031-01-01T00:00:00Z"));
        assertThat(tickets.get(0).faultCode()).isEqualTo("BRAKE");
        assertThat(tickets.get(0).severity()).isEqualTo(Severity.BLOCKING);
        assertThat(tickets.get(2).closedAt()).isEqualTo(Instant.parse("2026-11-05T08:00:00Z"));
    }

    @Test
    void clientTicketsCanBeFilteredByStatus() {
        // Testa: o filtro por estado da lista.
        // Como: os mesmos três tickets, pedidos só OPEN, só CLOSED, e ASSIGNED.
        // Espera: OPEN dá o aberto, CLOSED dá os dois fechados, ASSIGNED dá nada.
        var organisation= organisationWithTickets();

        assertThat(repository.clientTickets(organisation.clientId(), java.util.Set.of(TicketStatus.OPEN)))
                .extracting(ClientTicket::vehicleCode).containsExactly(organisation.open());
        assertThat(repository.clientTickets(organisation.clientId(), java.util.Set.of(TicketStatus.CLOSED)))
                .extracting(ClientTicket::vehicleCode).containsExactly(organisation.closedLate(), organisation.closedInTime());
        assertThat(repository.clientTickets(organisation.clientId(), java.util.Set.of(TicketStatus.ASSIGNED))).isEmpty();
    }

    @Test
    void clientWithoutTicketsGetsAnEmptyList() {
        // Testa: um cliente cujos veículos nunca tiveram ticket.
        // Como: um cliente novo, sem veículos.
        // Espera: lista vazia.
        assertThat(repository.clientTickets(fixtures.client("Client no tickets " + UUID.randomUUID()), java.util.Set.of()))
                .isEmpty();
    }

    @Test
    void clientTicketDetailAddsTheRepairAndTheCauseAndIsScopedToTheClient() {
        // Testa: o detalhe de um ticket da organização, com as notas e a causa, e o escopo por cliente.
        // Como: o ticket fechado a tempo recebe notas e causa; pede-se com o cliente certo, com o outro cliente e com ids inválidos.
        // Espera: o cliente certo recebe o detalhe com notas e causa; o outro cliente, um UUID novo e "x" recebem vazio.
        var organisation= organisationWithTickets();
        var ticket= ticketOf(organisation.closedInTime());
        jdbc.sql("UPDATE maintenance_ticket SET repair_notes = 'Replaced the pads', damage_cause = 'Worn out by use' WHERE id = CAST(? AS uuid)")
                .params(ticket).update();

        var detail= repository.clientTicket(organisation.clientId(), ticket).orElseThrow();

        assertThat(detail.id()).isEqualTo(ticket);
        assertThat(detail.vehicleCode()).isEqualTo(organisation.closedInTime());
        assertThat(detail.status()).isEqualTo(TicketStatus.CLOSED);
        assertThat(detail.closedWithinSla()).isTrue();
        assertThat(detail.repairNotes()).isEqualTo("Replaced the pads");
        assertThat(detail.damageCause()).isEqualTo("Worn out by use");
        var otherClient= jdbc.sql("""
                        SELECT CAST(v.client_id AS text) FROM vehicle v WHERE v.code = ?""")
                .params(organisation.other()).query(String.class).single();
        assertThat(repository.clientTicket(otherClient, ticket)).isEmpty();
        assertThat(repository.clientTicket(organisation.clientId(), UUID.randomUUID().toString())).isEmpty();
        assertThat(repository.clientTicket(organisation.clientId(), "x")).isEmpty();
    }

    @Test
    void ticketOfAnOpenRepairHasNoNotesYet() {
        // Testa: um ticket ainda aberto não tem notas nem causa.
        // Como: detalhe do ticket aberto do cliente.
        // Espera: estado OPEN, closedWithinSla e notas nulos.
        var organisation= organisationWithTickets();

        var detail= repository.clientTicket(organisation.clientId(), ticketOf(organisation.open())).orElseThrow();

        assertThat(detail.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(detail.closedWithinSla()).isNull();
        assertThat(detail.repairNotes()).isNull();
        assertThat(detail.damageCause()).isNull();
    }

    @Test
    void closedTicketsComeNewestClosedFirstWithTheirBilling() {
        // Testa: closedTickets lista só os tickets fechados, do fecho mais recente para o mais antigo.
        // Como: um veículo novo com dois tickets fechados em dias diferentes e um ticket aberto.
        // Espera: só os dois fechados, o mais recente primeiro, com o cliente, billing FREE e sem viagem.
        var vehicle= fixtures.vehicle();
        var earlier= Instant.parse("2026-11-20T10:00:00Z");
        var later= Instant.parse("2026-11-25T10:00:00Z");
        fixtures.ticket(vehicle, earlier.plus(Duration.ofHours(2)), earlier);
        fixtures.ticket(vehicle, later.minus(Duration.ofHours(2)), later);
        fixtures.openTicket(vehicle, "MINOR", Instant.now().plus(Duration.ofHours(10)));

        var closed= repository.closedTickets().stream().filter(ticket -> ticket.vehicleCode().equals(vehicle)).toList();

        assertThat(closed).extracting(ClosedTicketView::closedAt).containsExactly(later, earlier);
        assertThat(closed).extracting(ClosedTicketView::closedWithinSla).containsExactly(false, true);
        assertThat(closed).allSatisfy(ticket -> {
            assertThat(ticket.clientName()).isEqualTo("Demo Municipality");
            assertThat(ticket.billing()).isEqualTo(Billing.FREE);
            assertThat(ticket.chargedTrip()).isNull();
        });
    }
}

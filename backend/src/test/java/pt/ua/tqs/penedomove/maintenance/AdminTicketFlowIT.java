package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * US10.2 end to end, through HTTP and the real database. Not transactional, so the concurrent reassignments really
 * run in two transactions; each test makes its own clients, hubs, vehicles and accounts, and only looks at its own
 * tickets, because the list also holds those other tests leave behind. Uses the default context, so it shares the
 * cached Spring context (and its connection pool) with the other integration tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminTicketFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TicketAssignmentService assignments;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private UrgencyPolicy urgency;

    private final JsonMapper json= JsonMapper.builder().build();

    private Fixtures fixtures;
    private Fixtures.Staff admin;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        admin= fixtures.staff("Rui", "ADMIN", "ACTIVE");
    }

    private String vehicleOfNewClient(String clientName) {
        var client= fixtures.client(clientName + " " + UUID.randomUUID());
        return fixtures.vehicle(client, fixtures.hub(client, 10), "E_BIKE", "MAINTENANCE");
    }

    private JsonNode asAdmin(String url, String... query) throws Exception {
        var request= get(url).with(user(admin.email()).roles("ADMIN"));
        for (int i= 0; i < query.length; i+= 2) {
            request.param(query[i], query[i + 1]);
        }
        return body(mvc.perform(request).andExpect(status().isOk()));
    }

    private ResultActions reassign(String ticket, String technicianId) throws Exception {
        return mvc.perform(put("/api/admin/tickets/%s/assignee".formatted(ticket)).with(csrf())
                .with(user(admin.email()).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"technicianId\":\"%s\"}".formatted(technicianId)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static List<JsonNode> only(JsonNode list, String... ids) {
        var mine= List.of(ids);
        var found= new ArrayList<JsonNode>();
        list.forEach(item -> {
            if (mine.contains(item.get("id").asString())) {
                found.add(item);
            }
        });
        return found;
    }

    private static List<String> field(List<JsonNode> items, String name) {
        return items.stream().map(item -> item.get(name).asString()).toList();
    }

    @Test
    void listOfEveryClientIsOrderedByTimeLeftAndCanBeFilteredByUrgency() throws Exception {
        // Testa: AC1 e AC2 contra a BD, GET /api/admin/tickets com e sem ?urgency=OVERDUE,DUE_SOON.
        // Como: dois clientes; um ticket MINOR com prazo a +10 h (ON_TRACK, cliente A, o primeiro a ser aberto), BLOCKING a -1 h (OVERDUE, B) e a +3 h (DUE_SOON, A), e um CLOSED de B.
        // Espera: sem filtro, os três abertos por prazo (vencido, 3 h, 10 h), com os nomes dos clientes, timeLeft e urgência; o CLOSED nunca aparece; com o filtro, só o vencido e o de 3 h.
        var now= Instant.now();
        var onTrack= fixtures.openTicket(vehicleOfNewClient("Penedo"), "MINOR", now.plus(Duration.ofHours(10)));
        var overdue= fixtures.openTicket(vehicleOfNewClient("Sintra"), "BLOCKING", now.minus(Duration.ofHours(1)));
        var dueSoon= fixtures.openTicket(vehicleOfNewClient("Penedo"), "BLOCKING", now.plus(Duration.ofHours(3)));
        var closedVehicle= vehicleOfNewClient("Sintra");
        fixtures.ticket(closedVehicle, now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(3)));
        var closed= jdbc.sql("SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?")
                .params(closedVehicle).query(String.class).single();

        var all= only(asAdmin("/api/admin/tickets"), onTrack, overdue, dueSoon, closed);

        assertThat(field(all, "id")).containsExactly(overdue, dueSoon, onTrack);
        assertThat(field(all, "urgency")).containsExactly("OVERDUE", "DUE_SOON", "ON_TRACK");
        assertThat(field(all, "clientName")).allSatisfy(name -> assertThat(name).matches("(Penedo|Sintra) .*"));
        assertThat(all.get(0).get("clientName").asString()).startsWith("Sintra");
        assertThat(all.get(0).get("timeLeft").asLong()).isBetween(-61L, -60L);
        assertThat(all.get(1).get("timeLeft").asLong()).isBetween(178L, 180L);

        var critical= only(asAdmin("/api/admin/tickets", "urgency", "OVERDUE,DUE_SOON"), onTrack, overdue, dueSoon, closed);

        assertThat(field(critical, "id")).containsExactly(overdue, dueSoon);
    }

    @Test
    void reassignmentIsRecordedWithTheAuthorAndTheTime() throws Exception {
        // Testa: AC3 contra a BD, PUT .../assignee e GET .../assignments.
        // Como: ticket OPEN; o admin atribui-o à Ana e depois passa-o ao Bruno.
        // Espera: a resposta mostra o ticket ASSIGNED ao Bruno; o histórico tem as duas mudanças por ordem, ambas com o admin como autor e hora entre o início e o fim dos pedidos.
        var ticket= fixtures.openTicket(vehicleOfNewClient("Penedo"), "BLOCKING", Instant.now().plus(Duration.ofHours(10)));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var bruno= fixtures.staff("Bruno", "TECHNICIAN", "ACTIVE");
        var before= Instant.now().truncatedTo(ChronoUnit.MICROS);

        reassign(ticket, ana.id()).andExpect(status().isOk());
        var answer= body(reassign(ticket, bruno.id()).andExpect(status().isOk()));
        var after= Instant.now();

        assertThat(answer.get("status").asString()).isEqualTo("ASSIGNED");
        assertThat(answer.get("assignee").get("id").asString()).isEqualTo(bruno.id());
        assertThat(answer.get("assignee").get("name").asString()).isEqualTo("Bruno");
        var history= asAdmin("/api/admin/tickets/%s/assignments".formatted(ticket));
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).get("from").isNull()).isTrue();
        assertThat(history.get(0).get("to").get("id").asString()).isEqualTo(ana.id());
        assertThat(history.get(1).get("from").get("id").asString()).isEqualTo(ana.id());
        assertThat(history.get(1).get("to").get("id").asString()).isEqualTo(bruno.id());
        history.forEach(change -> {
            assertThat(change.get("changedBy").get("id").asString()).isEqualTo(admin.id());
            assertThat(change.get("changedBy").get("name").asString()).isEqualTo("Rui");
            assertThat(Instant.parse(change.get("changedAt").asString())).isBetween(before, after);
        });
        var stored= jdbc.sql("""
                        SELECT count(*) FROM ticket_assignment
                        WHERE ticket_id = CAST(? AS uuid) AND changed_by = CAST(? AS uuid)""")
                .params(ticket, admin.id()).query(Long.class).single();
        assertThat(stored).isEqualTo(2);
    }

    @Test
    void refusedReassignmentsChangeNothing() throws Exception {
        // Testa: as recusas pelo caminho completo (técnico que não é técnico, mesmo técnico, ticket inexistente).
        // Como: ticket atribuído à Ana; reatribuir a um USER, de novo à Ana e um ticket que não existe.
        // Espera: 400, 409 e 404 com {"message"}; o histórico continua com uma só mudança.
        var ticket= fixtures.openTicket(vehicleOfNewClient("Penedo"), "BLOCKING", Instant.now().plus(Duration.ofHours(10)));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var user= fixtures.staff("Uma", "USER", "ACTIVE");
        reassign(ticket, ana.id()).andExpect(status().isOk());

        assertThat(body(reassign(ticket, user.id()).andExpect(status().isBadRequest())).get("message").asString())
                .isEqualTo("The account is not a technician.");
        assertThat(body(reassign(ticket, ana.id()).andExpect(status().isConflict())).get("message").asString())
                .isEqualTo("The ticket is already assigned to this technician.");
        reassign(UUID.randomUUID().toString(), ana.id()).andExpect(status().isNotFound());
        assertThat(asAdmin("/api/admin/tickets/%s/assignments".formatted(ticket)).size()).isEqualTo(1);
    }

    @Test
    void twoReassignmentsAtTheSameTimeAreBothRecordedOneAfterTheOther() throws Exception {
        // Testa: o lock FOR UPDATE, duas reatribuições simultâneas não se perdem.
        // Como: a reatribuição A (para a Ana) fica com a transação aberta; a B (para o Bruno) começa e tem de esperar pelo lock (visto em pg_stat_activity); depois A faz commit.
        // Espera: duas linhas em ticket_assignment, de ninguém para a Ana e da Ana para o Bruno, por ordem; o ticket fica com o Bruno. Sem o lock, B leria o ticket sem técnico e gravaria from = null.
        var ticket= fixtures.openTicket(vehicleOfNewClient("Penedo"), "BLOCKING", Instant.now().plus(Duration.ofHours(10)));
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var bruno= fixtures.staff("Bruno", "TECHNICIAN", "ACTIVE");
        var aAssigned= new CountDownLatch(1);
        var aMayCommit= new CountDownLatch(1);
        var inTransaction= new TransactionTemplate(transactions);

        try (var pool= Executors.newFixedThreadPool(2)) {
            var a= pool.submit(() -> inTransaction.executeWithoutResult(tx -> {
                assignments.assign(ticket, ana.id(), admin.email());
                aAssigned.countDown();
                await(aMayCommit);
            }));
            assertThat(aAssigned.await(10, TimeUnit.SECONDS)).as("A assigned the ticket").isTrue();
            var b= pool.submit(() -> assignments.assign(ticket, bruno.id(), admin.email()));
            try {
                assertThat(waitsForTheTicketLock()).as("B waits for the lock A holds").isTrue();
            } finally {
                aMayCommit.countDown();
            }
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
        }

        var changes= jdbc.sql("""
                        SELECT coalesce(CAST(from_technician_id AS text), '-') || '>' || CAST(to_technician_id AS text)
                        FROM ticket_assignment WHERE ticket_id = CAST(? AS uuid) ORDER BY changed_at""")
                .params(ticket).query(String.class).list();
        assertThat(changes).containsExactly("->" + ana.id(), ana.id() + ">" + bruno.id());
        var assignee= jdbc.sql("SELECT CAST(assignee_id AS text) FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).single();
        assertThat(assignee).isEqualTo(bruno.id());
    }

    @Test
    void configuredWindowIsFourHours() {
        // Testa: a propriedade penedomove.maintenance.sla.due-soon=4h chega à política usada pela aplicação.
        // Como: o bean UrgencyPolicy do contexto; prazo a 4 h e a 4 h e 1 s.
        // Espera: DUE_SOON e ON_TRACK.
        var now= Instant.parse("2026-12-06T10:00:00Z");

        assertThat(urgency.urgency(now.plus(Duration.ofHours(4)), now)).isEqualTo(Urgency.DUE_SOON);
        assertThat(urgency.urgency(now.plus(Duration.ofHours(4).plusSeconds(1)), now)).isEqualTo(Urgency.ON_TRACK);
    }

    /** True once another session waits for a row lock taken by SELECT ... FOR UPDATE on a ticket; gives up after 10 s. */
    private boolean waitsForTheTicketLock() throws InterruptedException {
        var deadline= System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            var waiting= jdbc.sql("""
                            SELECT count(*) FROM pg_stat_activity
                            WHERE datname = current_database() AND pid <> pg_backend_pid() AND wait_event_type = 'Lock'
                              AND query ILIKE '%FROM maintenance_ticket%FOR UPDATE%'""")
                    .query(Long.class).single();
            if (waiting > 0) {
                return true;
            }
            TimeUnit.MILLISECONDS.sleep(20);
        }
        return false;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The test did not release the first reassignment");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}

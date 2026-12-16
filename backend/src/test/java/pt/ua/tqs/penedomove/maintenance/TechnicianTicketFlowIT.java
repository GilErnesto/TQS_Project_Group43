package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US10.3 end to end, through HTTP and the real database. Not transactional, so two technicians really take the same
 * ticket in two transactions; each test makes its own client, hub, vehicle and accounts.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TechnicianTicketFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String ticket;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Technician flow " + UUID.randomUUID());
        var vehicle= fixtures.vehicle(client, fixtures.hub(client, 10), "E_BIKE", "MAINTENANCE");
        ticket= fixtures.openTicket(vehicle, "MINOR", Instant.now().plus(Duration.ofHours(10)));
    }

    private int take(Fixtures.Staff technician) throws Exception {
        return mvc.perform(post("/api/technician/tickets/%s/assign-to-me".formatted(ticket)).with(csrf())
                        .with(user(technician.email()).roles("TECHNICIAN")))
                .andReturn().getResponse().getStatus();
    }

    private long changes() {
        return jdbc.sql("SELECT count(*) FROM ticket_assignment WHERE ticket_id = CAST(? AS uuid)")
                .params(ticket).query(Long.class).single();
    }

    @Test
    void takingAnOpenTicketAssignsItAndRecordsTheTechnicianAsTheAuthor() throws Exception {
        // Testa: AC3 de ponta a ponta, tomar um ticket OPEN.
        // Como: a técnica Sofia toma o ticket por HTTP, com a base de dados real.
        // Espera: 200; o ticket fica ASSIGNED à Sofia e há uma linha de histórico com ela como autora.
        var sofia= fixtures.staff("Sofia", "TECHNICIAN", "ACTIVE");

        assertThat(take(sofia)).isEqualTo(200);

        var row= jdbc.sql("""
                        SELECT t.status, CAST(t.assignee_id AS text) AS assignee, CAST(h.changed_by AS text) AS author
                        FROM maintenance_ticket t JOIN ticket_assignment h ON h.ticket_id = t.id
                        WHERE t.id = CAST(? AS uuid)""")
                .params(ticket).query().singleRow();
        assertThat(row).containsEntry("status", "ASSIGNED").containsEntry("assignee", sofia.id())
                .containsEntry("author", sofia.id());
    }

    @Test
    void ticketOfAnotherTechnicianIsRefusedAndKeepsItsHolder() throws Exception {
        // Testa: tomar um ticket que já é de outro técnico.
        // Como: a Ana toma o ticket; depois o Bruno tenta tomá-lo.
        // Espera: 200 para a Ana, 409 para o Bruno; o ticket continua da Ana e há uma só linha de histórico.
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var bruno= fixtures.staff("Bruno", "TECHNICIAN", "ACTIVE");

        assertThat(take(ana)).isEqualTo(200);
        assertThat(take(bruno)).isEqualTo(409);

        assertThat(jdbc.sql("SELECT CAST(assignee_id AS text) FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).single()).isEqualTo(ana.id());
        assertThat(changes()).isEqualTo(1);
    }

    @Test
    void twoTechniciansTakingTheSameTicketAtOnceLeaveExactlyOneWinner() throws Exception {
        // Testa: dois técnicos tomam o mesmo ticket ao mesmo tempo.
        // Como: duas transações em paralelo, libertadas por um latch.
        // Espera: um 200 e um 409, o ticket tem um só técnico e uma só linha de histórico.
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");
        var bruno= fixtures.staff("Bruno", "TECHNICIAN", "ACTIVE");
        var start= new CountDownLatch(1);
        var pool= Executors.newFixedThreadPool(2);
        try {
            var results= new ArrayList<java.util.concurrent.Future<Integer>>();
            for (var technician : new Fixtures.Staff[] {ana, bruno}) {
                results.add(pool.submit(() -> {
                    start.await();
                    return take(technician);
                }));
            }
            start.countDown();
            var statuses= new ArrayList<Integer>();
            for (var result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(changes()).isEqualTo(1);
    }
}

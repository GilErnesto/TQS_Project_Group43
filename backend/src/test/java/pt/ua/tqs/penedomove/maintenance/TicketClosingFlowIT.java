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
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US10.4 end to end, through HTTP and the real database. Not transactional, so two closings really run in two
 * transactions; each test makes its own client, hub, vehicle, ticket and accounts.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketClosingFlowIT {

    private static final String BODY= """
            {"repairNotes": "Replaced the brake pads", "damageCause": "Worn out by use"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures() {
        return new Fixtures(jdbc);
    }

    private record Repair(String vehicle, String ticket, Fixtures.Staff technician) {
    }

    private Repair repair(int battery, Instant deadline, boolean taken) throws Exception {
        var fixtures= fixtures();
        var client= fixtures.client("Closing flow " + UUID.randomUUID());
        var vehicle= fixtures.vehicle(client, fixtures.hub(client, 10), "E_BIKE", "MAINTENANCE");
        fixtures.battery(vehicle, battery);
        var ticket= fixtures.openTicket(vehicle, "BLOCKING", deadline);
        var technician= fixtures.staff("Sofia", "TECHNICIAN", "ACTIVE");
        if (taken) {
            mvc.perform(post("/api/technician/tickets/%s/assign-to-me".formatted(ticket)).with(csrf())
                    .with(user(technician.email()).roles("TECHNICIAN")));
        }
        return new Repair(vehicle, ticket, technician);
    }

    private int close(Repair repair, Fixtures.Staff technician) throws Exception {
        return mvc.perform(post("/api/technician/tickets/%s/close".formatted(repair.ticket())).with(csrf())
                        .with(user(technician.email()).roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andReturn().getResponse().getStatus();
    }

    private String stateOf(String vehicle) {
        return jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(vehicle).query(String.class).single();
    }

    private String statusOf(String ticket) {
        return jdbc.sql("SELECT status FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).single();
    }

    private long ticketChanges(String vehicle) {
        return jdbc.sql("""
                        SELECT count(*) FROM vehicle_state_change s JOIN vehicle v ON v.id = s.vehicle_id
                        WHERE v.code = ? AND s.cause = 'TICKET'""")
                .params(vehicle).query(Long.class).single();
    }

    @Test
    void closingRecordsTheRepairAndPutsTheVehicleBackInService() throws Exception {
        // Testa: US10.4 AC1, AC2 e AC3 de ponta a ponta, com a bateria acima do mínimo e o prazo por cumprir.
        // Como: a Sofia toma o ticket de um veículo em MAINTENANCE com 80% e fecha-o por HTTP.
        // Espera: 200; ticket CLOSED com textos, billing FREE e dentro do prazo; veículo AVAILABLE; uma linha MAINTENANCE para AVAILABLE, causa TICKET, autora a Sofia.
        var repair= repair(80, Instant.now().plus(Duration.ofHours(10)), true);

        assertThat(close(repair, repair.technician())).isEqualTo(200);

        var ticket= jdbc.sql("""
                        SELECT status, repair_notes, damage_cause, billing, closed_within_sla,
                               closed_at IS NOT NULL AS has_closed_at
                        FROM maintenance_ticket WHERE id = CAST(? AS uuid)""")
                .params(repair.ticket()).query().singleRow();
        assertThat(ticket).containsEntry("status", "CLOSED")
                .containsEntry("repair_notes", "Replaced the brake pads")
                .containsEntry("damage_cause", "Worn out by use")
                .containsEntry("billing", "FREE")
                .containsEntry("closed_within_sla", true)
                .containsEntry("has_closed_at", true);
        assertThat(stateOf(repair.vehicle())).isEqualTo("AVAILABLE");
        var change= jdbc.sql("""
                        SELECT s.from_state, s.to_state, CAST(s.changed_by AS text) AS changed_by
                        FROM vehicle_state_change s JOIN vehicle v ON v.id = s.vehicle_id
                        WHERE v.code = ? AND s.cause = 'TICKET'""")
                .params(repair.vehicle()).query().singleRow();
        assertThat(change).containsEntry("from_state", "MAINTENANCE").containsEntry("to_state", "AVAILABLE")
                .containsEntry("changed_by", repair.technician().id());
    }

    @Test
    void vehicleBelowTheMinimumBatteryStaysUnavailableAfterTheRepair() throws Exception {
        // Testa: AC2 e BR14, com 19% o veículo fica UNAVAILABLE; com 20% fica AVAILABLE.
        // Como: dois veículos em MAINTENANCE, com 19% e 20%; a Sofia fecha os dois tickets.
        // Espera: o de 19% fica UNAVAILABLE, o de 20% fica AVAILABLE, e os dois registam a mudança com causa TICKET.
        var low= repair(19, Instant.now().plus(Duration.ofHours(10)), true);
        var enough= repair(20, Instant.now().plus(Duration.ofHours(10)), true);

        assertThat(close(low, low.technician())).isEqualTo(200);
        assertThat(close(enough, enough.technician())).isEqualTo(200);

        assertThat(stateOf(low.vehicle())).isEqualTo("UNAVAILABLE");
        assertThat(stateOf(enough.vehicle())).isEqualTo("AVAILABLE");
        assertThat(ticketChanges(low.vehicle())).isEqualTo(1);
        assertThat(ticketChanges(enough.vehicle())).isEqualTo(1);
    }

    @Test
    void ticketClosedAfterItsDeadlineIsRecordedAsNotWithinTheSla() throws Exception {
        // Testa: AC3, fechar depois do prazo é permitido e fica registado.
        // Como: ticket com o prazo uma hora no passado, fechado pela Sofia.
        // Espera: 200 e closed_within_sla false.
        var repair= repair(80, Instant.now().minus(Duration.ofHours(1)), true);

        assertThat(close(repair, repair.technician())).isEqualTo(200);

        assertThat(jdbc.sql("SELECT closed_within_sla FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(repair.ticket()).query(Boolean.class).single()).isFalse();
    }

    @Test
    void closingByAnotherTechnicianOrBeforeAnyoneTookTheTicketChangesNothing() throws Exception {
        // Testa: só o técnico atribuído fecha, e só um ticket que foi tomado.
        // Como: o Bruno tenta fechar o ticket da Sofia; depois a Ana tenta fechar um ticket que ninguém tomou.
        // Espera: 409 nos dois; os tickets continuam ASSIGNED e OPEN, os veículos em MAINTENANCE, sem linhas de histórico.
        var taken= repair(80, Instant.now().plus(Duration.ofHours(10)), true);
        var untaken= repair(80, Instant.now().plus(Duration.ofHours(10)), false);
        var bruno= fixtures().staff("Bruno", "TECHNICIAN", "ACTIVE");

        assertThat(close(taken, bruno)).isEqualTo(409);
        assertThat(close(untaken, untaken.technician())).isEqualTo(409);

        assertThat(statusOf(taken.ticket())).isEqualTo("ASSIGNED");
        assertThat(statusOf(untaken.ticket())).isEqualTo("OPEN");
        assertThat(stateOf(taken.vehicle())).isEqualTo("MAINTENANCE");
        assertThat(stateOf(untaken.vehicle())).isEqualTo("MAINTENANCE");
        assertThat(ticketChanges(taken.vehicle())).isZero();
        assertThat(ticketChanges(untaken.vehicle())).isZero();
    }

    @Test
    void closingTwiceAtOnceLeavesExactlyOneClosing() throws Exception {
        // Testa: dois pedidos de fecho do mesmo ticket ao mesmo tempo.
        // Como: duas transações em paralelo, libertadas por um latch.
        // Espera: um 200 e um 409; uma só linha de histórico do veículo e o veículo AVAILABLE.
        var repair= repair(80, Instant.now().plus(Duration.ofHours(10)), true);
        var start= new CountDownLatch(1);
        var pool= Executors.newFixedThreadPool(2);
        try {
            var results= new ArrayList<Future<Integer>>();
            for (int i= 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return close(repair, repair.technician());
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
        assertThat(ticketChanges(repair.vehicle())).isEqualTo(1);
        assertThat(stateOf(repair.vehicle())).isEqualTo("AVAILABLE");
    }
}

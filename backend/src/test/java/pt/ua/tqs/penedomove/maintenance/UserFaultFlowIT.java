package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * A fault reported by the rider after a trip, end to end through HTTP and the real database: the ticket appears for the
 * client manager, a technician takes it and closes it, and the vehicle goes back into service.
 */
@SpringBootTest
@AutoConfigureMockMvc
class UserFaultFlowIT {

    private static final String CLOSING= """
            {"repairNotes": "Replaced the brake pads", "damageCause": "Worn out by use"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String vehicle;
    private String rider;
    private String trip;
    private MockHttpSession manager;

    @BeforeEach
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("User fault " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        rider= fixtures.user();
        trip= fixtures.endedTrip(vehicle, hub, rider, Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:20:00Z"));
        manager= loginAsManagerOf(client);
    }

    private MockHttpSession loginAsManagerOf(String clientId) throws Exception {
        var email= "fault-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private int report(String tripId, String fault, String severity) throws Exception {
        return mvc.perform(post("/api/user/faults").with(csrf()).with(user(Fixtures.emailOf(rider)).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":\"%s\",\"faultCode\":\"%s\",\"severity\":\"%s\"}".formatted(tripId, fault, severity)))
                .andReturn().getResponse().getStatus();
    }

    private String stateOfVehicle() {
        return jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(vehicle).query(String.class).single();
    }

    private long ticketsOfVehicle() {
        return jdbc.sql("""
                        SELECT count(*) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?""")
                .params(vehicle).query(Long.class).single();
    }

    private String ticketId() {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    @Test
    void reportedFaultBecomesATicketTheManagerSeesAndATechnicianClosesIt() throws Exception {
        // Testa: o ciclo completo, o utilizador reporta, o gestor vê o ticket, o técnico fica com ele e fecha-o.
        // Como: a Rita reporta travões bloqueantes depois da viagem; o gestor lista; a Sofia toma e fecha o ticket.
        // Espera: 201; veículo em MAINTENANCE; ticket OPEN aberto pela Rita; o gestor vê OPEN, depois ASSIGNED, depois CLOSED; o veículo volta a AVAILABLE.
        assertThat(report(trip, "BRAKE", "BLOCKING")).isEqualTo(201);

        assertThat(stateOfVehicle()).isEqualTo("MAINTENANCE");
        var row= jdbc.sql("""
                        SELECT fault_code, severity, status, CAST(opened_by AS text) AS opened_by
                        FROM maintenance_ticket WHERE id = CAST(? AS uuid)""")
                .params(ticketId()).query().singleRow();
        assertThat(row).containsEntry("fault_code", "BRAKE").containsEntry("severity", "BLOCKING")
                .containsEntry("status", "OPEN").containsEntry("opened_by", rider);
        mvc.perform(get("/api/client/tickets").session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].status".formatted(vehicle), contains("OPEN")))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].faultCode".formatted(vehicle), contains("BRAKE")));

        var sofia= fixtures.staff("Sofia", "TECHNICIAN", "ACTIVE");
        mvc.perform(post("/api/technician/tickets/%s/assign-to-me".formatted(ticketId())).with(csrf())
                        .with(user(sofia.email()).roles("TECHNICIAN")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/client/tickets").session(manager))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].status".formatted(vehicle), contains("ASSIGNED")));

        mvc.perform(post("/api/technician/tickets/%s/close".formatted(ticketId())).with(csrf())
                        .with(user(sofia.email()).roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content(CLOSING))
                .andExpect(status().isOk());
        mvc.perform(get("/api/client/tickets").session(manager))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].status".formatted(vehicle), contains("CLOSED")));
        assertThat(stateOfVehicle()).isEqualTo("AVAILABLE");
    }

    @Test
    void reportingTheSameVehicleTwiceKeepsASingleTicket() throws Exception {
        // Testa: um veículo só tem um ticket aberto.
        // Como: a Rita reporta duas vezes a mesma viagem.
        // Espera: 201 e depois 409; um só ticket.
        assertThat(report(trip, "MOTOR", "MINOR")).isEqualTo(201);
        assertThat(report(trip, "MOTOR", "MINOR")).isEqualTo(409);

        assertThat(ticketsOfVehicle()).isEqualTo(1);
    }

    @Test
    void anotherRidersTripOrAnUnknownOneOpensNothing() throws Exception {
        // Testa: só se reporta o veículo de uma viagem própria.
        // Como: a Rita reporta a viagem de outra pessoa e depois um id que não existe.
        // Espera: 404 nos dois; nenhum ticket e o veículo continua AVAILABLE.
        var other= fixtures.user();
        var othersTrip= fixtures.endedTrip(vehicle, hub, other, Instant.parse("2026-12-02T10:00:00Z"), Instant.parse("2026-12-02T10:20:00Z"));

        assertThat(report(othersTrip, "BRAKE", "BLOCKING")).isEqualTo(404);
        assertThat(report(UUID.randomUUID().toString(), "BRAKE", "BLOCKING")).isEqualTo(404);

        assertThat(ticketsOfVehicle()).isZero();
        assertThat(stateOfVehicle()).isEqualTo("AVAILABLE");
    }

    @Test
    void aVehicleThatSomeoneElseIsRidingRightNowIsNotPutInMaintenance() throws Exception {
        // Testa: o veículo já está noutra viagem, o ticket espera pelo fim dela (regra do US10.1).
        // Como: o veículo passa a IN_USE e a Rita reporta a viagem antiga.
        // Espera: 409; nenhum ticket e o veículo continua IN_USE.
        jdbc.sql("UPDATE vehicle SET state = 'IN_USE' WHERE code = ?").params(vehicle).update();

        assertThat(report(trip, "BRAKE", "BLOCKING")).isEqualTo(409);

        assertThat(ticketsOfVehicle()).isZero();
        assertThat(stateOfVehicle()).isEqualTo("IN_USE");
    }

    @Test
    void aMissingFaultTypeIs400AndOpensNothing() throws Exception {
        // Testa: a avaria é obrigatória.
        // Como: a Rita reporta com a avaria vazia.
        // Espera: 400; nenhum ticket.
        assertThat(report(trip, "", "MINOR")).isEqualTo(400);

        assertThat(ticketsOfVehicle()).isZero();
    }
}

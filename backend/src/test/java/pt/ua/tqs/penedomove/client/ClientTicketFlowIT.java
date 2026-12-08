package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
 * US10.6 end to end, through HTTP and the real database, with a real login. Each test makes its own clients, hubs,
 * vehicles and tickets, and only looks at its own rows.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClientTicketFlowIT {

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
    private String openVehicle;
    private String inTimeVehicle;
    private String lateVehicle;
    private String otherVehicle;
    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Ticket flow " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        var other= fixtures.client("Ticket flow other " + UUID.randomUUID());
        var otherHub= fixtures.hub(other, 10);
        openVehicle= fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        inTimeVehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        lateVehicle= fixtures.vehicle(client, hub, "E_SCOOTER", "AVAILABLE");
        otherVehicle= fixtures.vehicle(other, otherHub, "E_BIKE", "MAINTENANCE");
        var open= fixtures.openTicket(openVehicle, "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        var technician= fixtures.staff("Sofia", "TECHNICIAN", "ACTIVE");
        jdbc.sql("UPDATE maintenance_ticket SET status = 'ASSIGNED', assignee_id = CAST(? AS uuid) WHERE id = CAST(? AS uuid)")
                .params(technician.id(), open).update();
        fixtures.ticket(inTimeVehicle, Instant.parse("2026-11-05T09:00:00Z"), Instant.parse("2026-11-05T08:00:00Z"));
        fixtures.ticket(lateVehicle, Instant.parse("2026-11-10T09:00:00Z"), Instant.parse("2026-11-10T10:00:00Z"));
        fixtures.openTicket(otherVehicle, "BLOCKING", Instant.parse("2031-01-01T00:00:00Z"));
        session= loginAsManagerOf(client);
    }

    private MockHttpSession loginAsManagerOf(String clientId) throws Exception {
        var email= "tickets-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String ticketOf(String vehicle) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    @Test
    void managerSeesTheTicketsOfTheirOrganisationWithStateDeadlineAndSlaResult() throws Exception {
        // Testa: US10.6 AC1 e AC2, só os tickets da organização, com estado, prazo e resultado do SLA.
        // Como: o gestor faz login e lista; a organização tem um ticket atribuído, um fechado a tempo e outro fechado tarde; outra organização tem um aberto.
        // Espera: 200 com os três veículos da organização e nenhum do outro; estados ASSIGNED e CLOSED; closedWithinSla nulo, verdadeiro e falso; sem técnico, billing nem viagem no JSON.
        mvc.perform(get("/api/client/tickets").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].vehicleCode", containsInAnyOrder(openVehicle, inTimeVehicle, lateVehicle)))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].status".formatted(openVehicle), contains("ASSIGNED")))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].slaDeadline".formatted(openVehicle),
                        contains("2031-01-01T00:00:00Z")))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].closedWithinSla".formatted(openVehicle), contains((Object) null)))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].status".formatted(inTimeVehicle), contains("CLOSED")))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].closedWithinSla".formatted(inTimeVehicle), contains(true)))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].closedWithinSla".formatted(lateVehicle), contains(false)))
                .andExpect(jsonPath("$[*].assignee").doesNotExist())
                .andExpect(jsonPath("$[*].billing").doesNotExist())
                .andExpect(jsonPath("$[*].chargedTrip").doesNotExist())
                .andExpect(jsonPath("$[*].repairNotes").doesNotExist());
    }

    @Test
    void statusFilterKeepsOnlyTheTicketsOfThoseStates() throws Exception {
        // Testa: o filtro ?status=, por exemplo para ver só o que está fora de serviço.
        // Como: a lista com status=OPEN,ASSIGNED e com status=CLOSED.
        // Espera: o primeiro dá só o ticket atribuído; o segundo só os dois fechados.
        mvc.perform(get("/api/client/tickets").param("status", "OPEN,ASSIGNED").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].vehicleCode", contains(openVehicle)));
        mvc.perform(get("/api/client/tickets").param("status", "CLOSED").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].vehicleCode", containsInAnyOrder(inTimeVehicle, lateVehicle)));
    }

    @Test
    void detailShowsWhatWasRepairedAndOtherOrganisationsTicketIsNotFound() throws Exception {
        // Testa: o detalhe de um ticket da organização e o escopo por organização.
        // Como: o ticket fechado a tempo recebe notas e causa; o gestor pede o detalhe dele e o de um ticket de outra organização.
        // Espera: 200 com notas, causa e closedWithinSla verdadeiro; 404 para o ticket alheio e para um id desconhecido.
        var ticket= ticketOf(inTimeVehicle);
        jdbc.sql("UPDATE maintenance_ticket SET repair_notes = 'Replaced the pads', damage_cause = 'Worn out by use' WHERE id = CAST(? AS uuid)")
                .params(ticket).update();

        mvc.perform(get("/api/client/tickets/" + ticket).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleCode").value(inTimeVehicle))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedWithinSla").value(true))
                .andExpect(jsonPath("$.repairNotes").value("Replaced the pads"))
                .andExpect(jsonPath("$.damageCause").value("Worn out by use"))
                .andExpect(jsonPath("$.billing").doesNotExist())
                .andExpect(jsonPath("$.chargedTrip").doesNotExist());
        mvc.perform(get("/api/client/tickets/" + ticketOf(otherVehicle)).session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/tickets/" + UUID.randomUUID()).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void ticketsAreReadOnlyForTheManager() throws Exception {
        // Testa: US10.6 AC1, só leitura.
        // Como: o gestor tenta PUT, POST e DELETE ao ticket da organização.
        // Espera: 405 nos três e o ticket continua como estava.
        var ticket= ticketOf(inTimeVehicle);

        mvc.perform(put("/api/client/tickets/" + ticket).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/client/tickets/" + ticket).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/client/tickets/" + ticket).with(csrf()).session(session))
                .andExpect(status().isMethodNotAllowed());

        assertThat(jdbc.sql("SELECT status FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).single()).isEqualTo("CLOSED");
    }

    @Test
    void otherRolesAreForbiddenAndAnonymousIs401() throws Exception {
        // Testa: só o client manager vê esta área.
        // Como: GET com um técnico, um admin e um utilizador, e sem sessão.
        // Espera: 403 para os três papéis e 401 sem sessão.
        for (var role : new String[] {"TECHNICIAN", "ADMIN", "USER"}) {
            mvc.perform(get("/api/client/tickets").with(user("x@penedomove.test").roles(role)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/client/tickets")).andExpect(status().isUnauthorized());
    }
}

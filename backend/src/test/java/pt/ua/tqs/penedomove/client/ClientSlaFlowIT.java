package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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

@SpringBootTest
@AutoConfigureMockMvc
class ClientSlaFlowIT {

    private static final Instant BEFORE= Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    private MockHttpSession loginAsManagerOf(String clientId) throws Exception {
        var email= "sla-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(
                UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void managerSeesTheirHubsTicketsAndAgreedTargetsWithHighlights() throws Exception {
        // Testa: o SLA mostra disponibilidade por hub, tickets e objetivos, com os destaques abaixo do objetivo.
        // Como: cria dois hubs, uma bike e dois tickets na organização A e um hub em B; pede DAY 2026-11-02.
        // Espera: 200, objetivos 95 e 90, disponibilidade 100 e 0, belowTarget false e true, tickets 2, 1 e 50%.
        var orgA= fixtures.client("SLA Flow A");
        fixtures.slaTargets(orgA, 95, 90);
        var served= fixtures.hub(orgA, 5);
        var empty= fixtures.hub(orgA, 5);
        var bike= fixtures.vehicle(orgA, served, "E_BIKE", "AVAILABLE");
        fixtures.createdAt(bike, BEFORE);
        fixtures.ticket(bike, Instant.parse("2026-11-02T10:00:00Z"), Instant.parse("2026-11-02T09:00:00Z"));
        fixtures.ticket(bike, Instant.parse("2026-11-02T12:00:00Z"), null);
        var orgB= fixtures.client("SLA Flow B");
        fixtures.hub(orgB, 5);
        var session= loginAsManagerOf(orgA);

        mvc.perform(get("/api/client/sla").param("period", "DAY").param("date", "2026-11-02").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targets.availabilityPct").value(95.0))
                .andExpect(jsonPath("$.targets.ticketsWithinSlaPct").value(90.0))
                .andExpect(jsonPath("$.hubs[*].hubCode", containsInAnyOrder(served, empty)))
                .andExpect(jsonPath("$.hubs[?(@.hubCode == '%s')].availabilityPct".formatted(served), contains(100.0)))
                .andExpect(jsonPath("$.hubs[?(@.hubCode == '%s')].belowTarget".formatted(served), contains(false)))
                .andExpect(jsonPath("$.hubs[?(@.hubCode == '%s')].availabilityPct".formatted(empty), contains(0.0)))
                .andExpect(jsonPath("$.hubs[?(@.hubCode == '%s')].belowTarget".formatted(empty), contains(true)))
                .andExpect(jsonPath("$.tickets.due").value(2))
                .andExpect(jsonPath("$.tickets.withinSla").value(1))
                .andExpect(jsonPath("$.tickets.withinSlaPct").value(50.0))
                .andExpect(jsonPath("$.tickets.belowTarget").value(true));
    }
}

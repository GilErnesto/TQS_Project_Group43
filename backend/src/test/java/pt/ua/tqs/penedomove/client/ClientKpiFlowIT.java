package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.contains;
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
class ClientKpiFlowIT {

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

    private String manager(String clientId) {
        var email= "kpi-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(
                UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        return email;
    }

    private MockHttpSession login(String email) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void managerSeesOnlyTheirOrganisationsUsageForTheChosenDay() throws Exception {
        // Testa: o KPI diário do gestor conta só as viagens da sua organização no dia escolhido.
        // Como: cria duas organizações com viagens de 12 horas em A e 1 hora em B, ambas em 2026-11-02.
        // Espera: 200 com 1 viagem, 720 minutos, taxa 0.25 e só o hub da organização A em byHub.
        var orgA= fixtures.client("KPI Flow A");
        var orgB= fixtures.client("KPI Flow B");
        var hubA= fixtures.hub(orgA, 2);
        var hubB= fixtures.hub(orgB, 2);
        var bikeA= fixtures.vehicle(orgA, hubA, "E_BIKE", "AVAILABLE");
        fixtures.vehicle(orgA, hubA, "E_BIKE", "AVAILABLE");
        var bikeB= fixtures.vehicle(orgB, hubB, "E_BIKE", "AVAILABLE");
        fixtures.trip(bikeA, hubA, hubA, Instant.parse("2026-11-02T08:00:00Z"), Instant.parse("2026-11-02T20:00:00Z"));
        fixtures.trip(bikeB, hubB, hubB, Instant.parse("2026-11-02T08:00:00Z"), Instant.parse("2026-11-02T09:00:00Z"));
        var session= login(manager(orgA));

        mvc.perform(get("/api/client/kpis").param("period", "DAY").param("date", "2026-11-02").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-11-02"))
                .andExpect(jsonPath("$.total.trips").value(1))
                .andExpect(jsonPath("$.total.minutesInUse").value(720))
                .andExpect(jsonPath("$.total.utilizationRate").value(0.25))
                .andExpect(jsonPath("$.byHub[*].hubCode", contains(hubA)))
                .andExpect(jsonPath("$.byHub[0].utilizationRate").value(0.25))
                .andExpect(jsonPath("$.byVehicleType[0].vehicleType").value("E_BIKE"))
                .andExpect(jsonPath("$.byVehicleType[0].trips").value(1));
    }

    @Test
    void unknownPeriodIsABadRequest() throws Exception {
        // Testa: um período desconhecido nos KPI dá 400, com login real.
        // Como: cria um gestor numa organização nova, faz login e pede /api/client/kpis com period=YEAR.
        // Espera: 400.
        var session= login(manager(fixtures.client("KPI Flow C")));

        mvc.perform(get("/api/client/kpis").param("period", "YEAR").session(session))
                .andExpect(status().isBadRequest());
    }
}

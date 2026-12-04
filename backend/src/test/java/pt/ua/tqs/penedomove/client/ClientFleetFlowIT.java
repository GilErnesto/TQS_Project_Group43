package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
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
class ClientFleetFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private MockHttpSession loginAsManagerOf(String clientId) throws Exception {
        var email= "fleet-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void managerSeesTheirVehiclesWithHubsAndOnlyTheirOwnHubs() throws Exception {
        // Testa: o gestor vê os seus veículos com hub e bateria, e só os seus hubs, incluindo um veículo retirado.
        // Como: cria duas organizações com Fixtures, faz login do gestor e pede veículos e hubs.
        // Espera: 200 com os ids da organização (incluindo o RETIRED), hubCode, bateria 100 e 404 para o hub alheio.
        var fixtures= new Fixtures(jdbc);
        var org= fixtures.client("Client Fleet Org " + UUID.randomUUID());
        var other= fixtures.client("Client Fleet Other " + UUID.randomUUID());
        var centre= fixtures.hub(org, 10);
        var beach= fixtures.hub(org, 10);
        var theirs= fixtures.hub(other, 10);
        var bike= fixtures.vehicle(org, centre, "E_BIKE", "AVAILABLE");
        var retired= fixtures.vehicle(org, beach, "E_SCOOTER", "RETIRED");
        fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE");
        var session= loginAsManagerOf(org);

        mvc.perform(get("/api/client/vehicles").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(bike, retired)))
                .andExpect(jsonPath("$[?(@.id == '%s')].hubCode".formatted(bike), contains(centre)))
                .andExpect(jsonPath("$[?(@.id == '%s')].batteryPercent".formatted(bike), contains(100)))
                .andExpect(jsonPath("$[?(@.id == '%s')].state".formatted(retired), contains("RETIRED")));
        mvc.perform(get("/api/client/vehicles/" + bike).session(session))
                .andExpect(jsonPath("$.hubCode").value(centre));
        mvc.perform(get("/api/client/hubs").session(session))
                .andExpect(jsonPath("$[*].code", containsInAnyOrder(centre, beach)))
                .andExpect(jsonPath("$[?(@.code == '%s')].vehicles".formatted(centre), contains(1)));
        mvc.perform(get("/api/client/hubs/" + centre).session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/client/hubs/" + theirs).session(session)).andExpect(status().isNotFound());
    }
}

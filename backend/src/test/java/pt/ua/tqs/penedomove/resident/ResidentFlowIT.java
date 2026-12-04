package pt.ua.tqs.penedomove.resident;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import org.springframework.jdbc.core.simple.JdbcClient;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@SpringBootTest
@AutoConfigureMockMvc
class ResidentFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private ClientRepository clients;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private String org(String name) {
        var id= UUID.randomUUID().toString();
        clients.add(new Client(id, name, ClientType.MUNICIPALITY));
        new Fixtures(jdbc).permissions(id, "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:RESIDENT");
        return id;
    }

    private Account account(String email, Role role, String clientId) {
        var account= new Account(UUID.randomUUID().toString(), email, email, encoder.encode("correct-horse"), role, clientId, AccountStatus.ACTIVE);
        accounts.add(account);
        return account;
    }

    private MockHttpSession login(String email) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private ResultActions requestResidency(MockHttpSession session, String clientId) throws Exception {
        return mvc.perform(post("/api/user/resident-requests").with(csrf()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\"%s\"}".formatted(clientId)));
    }

    private MockHttpServletRequestBuilder vehiclesOf(MockHttpSession session, String clientId) {
        return get("/api/user/vehicles").param("clientId", clientId).session(session);
    }

    @Test
    void touristIsTreatedAsTouristUntilTheManagerApprovesAndThenSeesResidentVehicles() throws Exception {
        // Testa: que um turista só vê veículos públicos até o gestor aprovar o pedido de residência.
        // Como: cria o cliente R1 com gestor e utilizador, guarda um E_BIKE público e um E_SCOOTER de residente, pede via API, aprova e consulta.
        // Espera: antes da aprovação só R1-PUB aparece; o pedido fica PENDING (201) e após a aprovação (200) aparecem R1-PUB e R1-RES.
        var orgR1= org("Municipality R1");
        account("manager@r1.test", Role.CLIENT_MANAGER, orgR1);
        account("marta@r1.test", Role.USER, null);
        vehicles.save(new Vehicle("R1-PUB", VehicleState.AVAILABLE, 90, null, orgR1, VehicleType.E_BIKE));
        vehicles.save(new Vehicle("R1-RES", VehicleState.AVAILABLE, 90, null, orgR1, VehicleType.E_SCOOTER));
        var marta= login("marta@r1.test");
        var manager= login("manager@r1.test");

        mvc.perform(vehiclesOf(marta, orgR1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem("R1-PUB")))
                .andExpect(jsonPath("$[*].id", not(hasItem("R1-RES"))));

        requestResidency(marta, orgR1).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(vehiclesOf(marta, orgR1))
                .andExpect(jsonPath("$[*].id", not(hasItem("R1-RES"))));

        var pending= mvc.perform(get("/api/client/resident-requests").session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("marta@r1.test"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        var requestId= com.jayway.jsonpath.JsonPath.<String>read(pending, "$[0].id");

        mvc.perform(post("/api/client/resident-requests/" + requestId + "/approve").with(csrf()).session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mvc.perform(vehiclesOf(marta, orgR1))
                .andExpect(jsonPath("$[*].id", hasItem("R1-RES")))
                .andExpect(jsonPath("$[*].id", hasItem("R1-PUB")));
        mvc.perform(get("/api/user/resident-requests").session(marta))
                .andExpect(jsonPath("$[0].status").value("APPROVED"));
        mvc.perform(get("/api/client/users").session(manager))
                .andExpect(jsonPath("$[*].email", hasItem("marta@r1.test")));
    }

    @Test
    void approvalByOneClientDoesNotMakeTheUserAResidentOfAnotherAndOtherManagersCannotDecide() throws Exception {
        // Testa: que a aprovação de um cliente não torna o utilizador residente de outro, e que outro gestor não decide.
        // Como: cria os clientes R2 e R3 com gestores, pede residência no R2, tenta aprovar com o gestor do R3 e depois com o do R2.
        // Espera: a aprovação pelo gestor do R3 dá 404; pelo gestor do R2 dá 200; o utilizador não vê o veículo R3-RES.
        var orgR2= org("Municipality R2");
        var orgR3= org("Municipality R3");
        account("manager@r2.test", Role.CLIENT_MANAGER, orgR2);
        account("manager@r3.test", Role.CLIENT_MANAGER, orgR3);
        account("rui@r2.test", Role.USER, null);
        vehicles.save(new Vehicle("R3-RES", VehicleState.AVAILABLE, 90, null, orgR3, VehicleType.E_SCOOTER));
        var rui= login("rui@r2.test");
        var managerR2= login("manager@r2.test");
        var managerR3= login("manager@r3.test");

        var created= requestResidency(rui, orgR2).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var requestId= com.jayway.jsonpath.JsonPath.<String>read(created, "$.id");

        mvc.perform(post("/api/client/resident-requests/" + requestId + "/approve").with(csrf()).session(managerR3))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/client/resident-requests/" + requestId + "/approve").with(csrf()).session(managerR2))
                .andExpect(status().isOk());

        mvc.perform(vehiclesOf(rui, orgR3)).andExpect(jsonPath("$[*].id", not(hasItem("R3-RES"))));
    }

    @Test
    void rejectedUserStaysATouristAndCanAskAgain() throws Exception {
        // Testa: que um utilizador rejeitado continua turista e pode voltar a pedir residência.
        // Como: cria o cliente R4 com gestor e utilizador ana, pede residência, pede de novo, o gestor rejeita e pede outra vez.
        // Espera: o segundo pedido dá 409; após REJECTED o veículo R4-RES não aparece; o novo pedido dá 201.
        var orgR4= org("Municipality R4");
        account("manager@r4.test", Role.CLIENT_MANAGER, orgR4);
        account("ana@r4.test", Role.USER, null);
        vehicles.save(new Vehicle("R4-RES", VehicleState.AVAILABLE, 90, null, orgR4, VehicleType.E_SCOOTER));
        var ana= login("ana@r4.test");
        var manager= login("manager@r4.test");

        var created= requestResidency(ana, orgR4).andReturn().getResponse().getContentAsString();
        var requestId= com.jayway.jsonpath.JsonPath.<String>read(created, "$.id");
        requestResidency(ana, orgR4).andExpect(status().isConflict());

        mvc.perform(post("/api/client/resident-requests/" + requestId + "/reject").with(csrf()).session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(vehiclesOf(ana, orgR4)).andExpect(jsonPath("$[*].id", not(hasItem("R4-RES"))));

        requestResidency(ana, orgR4).andExpect(status().isCreated());
    }

    @Test
    void requestForAnUnknownClientIsRefused() throws Exception {
        // Testa: que um pedido de residência para um cliente inexistente é recusado com mensagem de erro.
        // Como: cria o utilizador zed, faz login e pede residência via API com o clientId "no-such-client".
        // Espera: resposta 400 com o campo message "Unknown client: no-such-client".
        account("zed@r5.test", Role.USER, null);
        var zed= login("zed@r5.test");

        requestResidency(zed, "no-such-client")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: no-such-client"));
    }
}

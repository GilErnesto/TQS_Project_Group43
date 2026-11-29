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
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;
import pt.ua.tqs.penedomove.vehicle.VehicleState;

@SpringBootTest
@AutoConfigureMockMvc
class ResidentFlowTest {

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
        clients.save(new Client("org-r1", "Municipality R1"));
        account("manager@r1.test", Role.CLIENT_MANAGER, "org-r1");
        account("marta@r1.test", Role.USER, null);
        vehicles.save(new Vehicle("R1-PUB", VehicleState.AVAILABLE, 90, null, "org-r1", false));
        vehicles.save(new Vehicle("R1-RES", VehicleState.AVAILABLE, 90, null, "org-r1", true));
        var marta= login("marta@r1.test");
        var manager= login("manager@r1.test");

        mvc.perform(vehiclesOf(marta, "org-r1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem("R1-PUB")))
                .andExpect(jsonPath("$[*].id", not(hasItem("R1-RES"))));

        requestResidency(marta, "org-r1").andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(vehiclesOf(marta, "org-r1"))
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

        mvc.perform(vehiclesOf(marta, "org-r1"))
                .andExpect(jsonPath("$[*].id", hasItem("R1-RES")))
                .andExpect(jsonPath("$[*].id", hasItem("R1-PUB")));
        mvc.perform(get("/api/user/resident-requests").session(marta))
                .andExpect(jsonPath("$[0].status").value("APPROVED"));
        mvc.perform(get("/api/client/users").session(manager))
                .andExpect(jsonPath("$[*].email", hasItem("marta@r1.test")));
    }

    @Test
    void approvalByOneClientDoesNotMakeTheUserAResidentOfAnotherAndOtherManagersCannotDecide() throws Exception {
        clients.save(new Client("org-r2", "Municipality R2"));
        clients.save(new Client("org-r3", "Municipality R3"));
        account("manager@r2.test", Role.CLIENT_MANAGER, "org-r2");
        account("manager@r3.test", Role.CLIENT_MANAGER, "org-r3");
        account("rui@r2.test", Role.USER, null);
        vehicles.save(new Vehicle("R3-RES", VehicleState.AVAILABLE, 90, null, "org-r3", true));
        var rui= login("rui@r2.test");
        var managerR2= login("manager@r2.test");
        var managerR3= login("manager@r3.test");

        var created= requestResidency(rui, "org-r2").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var requestId= com.jayway.jsonpath.JsonPath.<String>read(created, "$.id");

        mvc.perform(post("/api/client/resident-requests/" + requestId + "/approve").with(csrf()).session(managerR3))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/client/resident-requests/" + requestId + "/approve").with(csrf()).session(managerR2))
                .andExpect(status().isOk());

        mvc.perform(vehiclesOf(rui, "org-r3")).andExpect(jsonPath("$[*].id", not(hasItem("R3-RES"))));
    }

    @Test
    void rejectedUserStaysATouristAndCanAskAgain() throws Exception {
        clients.save(new Client("org-r4", "Municipality R4"));
        account("manager@r4.test", Role.CLIENT_MANAGER, "org-r4");
        account("ana@r4.test", Role.USER, null);
        vehicles.save(new Vehicle("R4-RES", VehicleState.AVAILABLE, 90, null, "org-r4", true));
        var ana= login("ana@r4.test");
        var manager= login("manager@r4.test");

        var created= requestResidency(ana, "org-r4").andReturn().getResponse().getContentAsString();
        var requestId= com.jayway.jsonpath.JsonPath.<String>read(created, "$.id");
        requestResidency(ana, "org-r4").andExpect(status().isConflict());

        mvc.perform(post("/api/client/resident-requests/" + requestId + "/reject").with(csrf()).session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mvc.perform(vehiclesOf(ana, "org-r4")).andExpect(jsonPath("$[*].id", not(hasItem("R4-RES"))));

        requestResidency(ana, "org-r4").andExpect(status().isCreated());
    }

    @Test
    void requestForAnUnknownClientIsRefused() throws Exception {
        account("zed@r5.test", Role.USER, null);
        var zed= login("zed@r5.test");

        requestResidency(zed, "no-such-client")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: no-such-client"));
    }
}

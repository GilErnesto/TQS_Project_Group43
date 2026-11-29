package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;

@SpringBootTest
@AutoConfigureMockMvc
class ClientBackofficeFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private ClientRepository clients;

    private String org(String name) {
        var id= UUID.randomUUID().toString();
        clients.save(new Client(id, name, ClientType.MUNICIPALITY));
        return id;
    }

    private Account account(String email, Role role, String clientId) {
        var account= new Account(
                UUID.randomUUID().toString(), email, email, encoder.encode("correct-horse"), role, clientId, AccountStatus.ACTIVE);
        accounts.add(account);
        return account;
    }

    private void vehicle(String id, String clientId) {
        vehicles.save(new Vehicle(id, VehicleState.AVAILABLE, 80, null, clientId, VehicleType.E_BIKE));
    }

    private MockHttpSession login(String email) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void managerSeesOnlyTheirOrganisationsVehiclesAndUsers() throws Exception {
        var orgA= org("Org A");
        var orgB= org("Org B");
        account("carlos@org-a.test", Role.CLIENT_MANAGER, orgA);
        account("emma@org-a.test", Role.USER, orgA);
        account("rui@org-b.test", Role.USER, orgB);
        vehicle("FA-1", orgA);
        vehicle("FA-2", orgA);
        vehicle("FB-1", orgB);
        var session= login("carlos@org-a.test");

        mvc.perform(get("/api/client/vehicles").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", containsInAnyOrder("FA-1", "FA-2")));
        mvc.perform(get("/api/client/users").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", containsInAnyOrder("carlos@org-a.test", "emma@org-a.test")));
    }

    @Test
    void anotherOrganisationsVehicleAndUserAreNotFoundByIdAndOwnOnesAre() throws Exception {
        var orgC= org("Org C");
        var orgD= org("Org D");
        account("carlos@org-c.test", Role.CLIENT_MANAGER, orgC);
        account("emma@org-c.test", Role.USER, orgC);
        var other= account("rui@org-d.test", Role.USER, orgD);
        vehicle("FC-1", orgC);
        vehicle("FD-1", orgD);
        var session= login("carlos@org-c.test");

        mvc.perform(get("/api/client/vehicles/FC-1").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/client/vehicles/FD-1").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/vehicles/nope").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/users/" + other.id()).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void otherRolesAndAnonymousCannotUseTheBackoffice() throws Exception {
        account("plain@example.test", Role.USER, org("Org E"));
        var session= login("plain@example.test");

        mvc.perform(get("/api/client/vehicles").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/users")).andExpect(status().isUnauthorized());
    }
}

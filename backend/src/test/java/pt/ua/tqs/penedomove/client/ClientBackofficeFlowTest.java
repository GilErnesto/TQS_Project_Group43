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

@SpringBootTest
@AutoConfigureMockMvc
class ClientBackofficeFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private PasswordEncoder encoder;

    private Account account(String email, Role role, String clientId) {
        var account= new Account(
                UUID.randomUUID().toString(), email, email, encoder.encode("correct-horse"), role, clientId, AccountStatus.ACTIVE);
        accounts.add(account);
        return account;
    }

    private void vehicle(String id, String clientId) {
        vehicles.save(new Vehicle(id, VehicleState.AVAILABLE, 80, null, clientId, false));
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
        account("carlos@org-a.test", Role.CLIENT_MANAGER, "org-a");
        account("emma@org-a.test", Role.USER, "org-a");
        account("rui@org-b.test", Role.USER, "org-b");
        vehicle("FA-1", "org-a");
        vehicle("FA-2", "org-a");
        vehicle("FB-1", "org-b");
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
        account("carlos@org-c.test", Role.CLIENT_MANAGER, "org-c");
        account("emma@org-c.test", Role.USER, "org-c");
        var other= account("rui@org-d.test", Role.USER, "org-d");
        vehicle("FC-1", "org-c");
        vehicle("FD-1", "org-d");
        var session= login("carlos@org-c.test");

        mvc.perform(get("/api/client/vehicles/FC-1").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/client/vehicles/FD-1").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/vehicles/nope").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/api/client/users/" + other.id()).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void managerWithoutOrganisationIsForbiddenAndSeesNothing() throws Exception {
        account("lost@example.test", Role.CLIENT_MANAGER, null);
        vehicle("FN-1", null);
        var session= login("lost@example.test");

        mvc.perform(get("/api/client/vehicles").session(session)).andExpect(status().isForbidden()).andExpect(content().string(""));
        mvc.perform(get("/api/client/users").session(session)).andExpect(status().isForbidden()).andExpect(content().string(""));
    }

    @Test
    void otherRolesAndAnonymousCannotUseTheBackoffice() throws Exception {
        account("plain@example.test", Role.USER, "org-e");
        var session= login("plain@example.test");

        mvc.perform(get("/api/client/vehicles").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/users")).andExpect(status().isUnauthorized());
    }
}

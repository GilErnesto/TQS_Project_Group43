package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import pt.ua.tqs.penedomove.resident.ResidentService;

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

    @Autowired
    private ResidentService residents;

    private String org(String name) {
        var id= UUID.randomUUID().toString();
        clients.add(new Client(id, name, ClientType.MUNICIPALITY));
        return id;
    }

    private Account account(String email, Role role, String clientId) {
        var account= new Account(
                UUID.randomUUID().toString(), email, email, encoder.encode("correct-horse"), role,
                role == Role.CLIENT_MANAGER ? clientId : null, AccountStatus.ACTIVE);
        accounts.add(account);
        if (role == Role.USER && clientId != null) {
            residents.approve(clientId, residents.request(account.id(), clientId).id());
        }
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
        // Testa: com login real, o gestor vê só os veículos e utilizadores da sua organização.
        // Como: cria duas organizações com gestor e utilizador, veículos FA-1, FA-2 e FB-1; faz login e pede as listas.
        // Espera: 200, com os veículos exatamente FA-1 e FA-2 e os emails do gestor e do utilizador de A.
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
        // Testa: por id, veículos e utilizadores de outra organização dão 404, e os da própria dão 200.
        // Como: cria as organizações C e D com veículos FC-1 e FD-1; faz login de C e pede recursos de C e D.
        // Espera: 200 para FC-1 e 404 para FD-1, para nope e para o utilizador de D.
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
    void aFormerManagerIsNoLongerListedAmongTheUsersOfTheOrganisation() throws Exception {
        // Testa: que um antigo gestor deixa de aparecer nos utilizadores da organização depois de perder o papel.
        // Como: cria os gestores Carlos e Ana de A e um administrador; o administrador tira a Carlos o papel de gestor e Ana pede a lista.
        // Espera: a alteração dá 200 e a lista de utilizadores de Ana contém só o email de Ana.
        var orgA= org("Org F");
        var carlos= account("carlos@org-f.test", Role.CLIENT_MANAGER, orgA);
        account("ana@org-f.test", Role.CLIENT_MANAGER, orgA);
        account("admin@org-f.test", Role.ADMIN, null);
        var admin= login("admin@org-f.test");

        mvc.perform(put("/api/admin/accounts/" + carlos.id() + "/role").session(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"TECHNICIAN\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/client/users").session(login("ana@org-f.test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", containsInAnyOrder("ana@org-f.test")));
    }

    @Test
    void otherRolesAndAnonymousCannotUseTheBackoffice() throws Exception {
        // Testa: um utilizador com papel USER e um pedido anónimo não acedem ao backoffice.
        // Como: cria um USER na organização E, faz login e pede vehicles com sessão e users sem sessão.
        // Espera: 403 para o USER em vehicles e 401 para o pedido anónimo em users.
        account("plain@example.test", Role.USER, org("Org E"));
        var session= login("plain@example.test");

        mvc.perform(get("/api/client/vehicles").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/users")).andExpect(status().isUnauthorized());
    }
}

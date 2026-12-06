package pt.ua.tqs.penedomove.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.mail.SimulatedEmailSender;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@SpringBootTest
@AutoConfigureMockMvc
class StaffAccountFlowIT {

    private static final Pattern TOKEN= Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private ClientRepository clients;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private SimulatedEmailSender mailer;

    private ResultActions loginAttempt(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private MockHttpSession login(String email, String password) throws Exception {
        var result= loginAttempt(email, password).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private Account activeAccount(String email, Role role) {
        var account= new Account(UUID.randomUUID().toString(), email, email, encoder.encode("correct-horse"), role, null,
                AccountStatus.ACTIVE);
        accounts.add(account);
        return account;
    }

    private ResultActions createStaff(MockHttpSession admin, String name, String email, String role, String clientId) throws Exception {
        var client= clientId == null ? "" : ",\"clientId\":\"%s\"".formatted(clientId);
        return mvc.perform(post("/api/admin/accounts").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"%s\",\"email\":\"%s\",\"role\":\"%s\"%s}".formatted(name, email, role, client)));
    }

    private String tokenSentTo(String email) {
        var sent= mailer.sentTo(email);
        assertThat(sent).hasSize(1);
        var matcher= TOKEN.matcher(sent.get(0).body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private ResultActions setPassword(String token, String password) throws Exception {
        return mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, password)));
    }

    @Test
    void adminCreatesATechnicianWhoSetsTheirOwnPasswordThroughTheEmailLink() throws Exception {
        // Testa: que o admin cria um técnico que define a sua palavra-passe pelo link enviado por email.
        // Como: cria o técnico sofia, confirma que a resposta não traz token nem palavra-passe, lê o token do email simulado, valida-o, define e usa a palavra-passe.
        // Espera: criação 201 PENDING_PASSWORD; login antes 401; palavra-passe de 7 caracteres 400; definição 204; área técnica 200; nova definição 410.
        var admin= login("admin", "admin");

        createStaff(admin, "Sofia", "sofia@staff.test", "TECHNICIAN", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andExpect(jsonPath("$.status").value("PENDING_PASSWORD"))
                .andExpect(content().string(not(containsString("token"))))
                .andExpect(content().string(not(containsString("password"))));
        loginAttempt("sofia@staff.test", "anything-at-all").andExpect(status().isUnauthorized());

        var token= tokenSentTo("sofia@staff.test");
        mvc.perform(get("/api/auth/password-setup/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("sofia@staff.test"));
        setPassword(token, "1234567").andExpect(status().isBadRequest());
        setPassword(token, "her-own-secret").andExpect(status().isNoContent());

        var session= login("sofia@staff.test", "her-own-secret");
        mvc.perform(get("/api/technician/alerts").session(session)).andExpect(status().isOk());
        setPassword(token, "another-secret").andExpect(status().isGone());
    }

    @Test
    void clientManagerIsLinkedToOneClientAndSeesOnlyThatOrganisation() throws Exception {
        // Testa: que um gestor de cliente fica ligado a um só cliente e vê apenas os veículos dessa organização.
        // Como: cria o cliente Staff Org com o veículo SO-1 e um veículo de outro cliente; o admin cria o gestor Carlos e define a palavra-passe pelo email.
        // Espera: criação 201 com clientId igual ao da organização; definição 204; GET /api/client/vehicles devolve só SO-1.
        var staffOrg= UUID.randomUUID().toString();
        clients.add(new Client(staffOrg, "Staff Org", ClientType.MUNICIPALITY));
        vehicles.save(new Vehicle("SO-1", VehicleState.AVAILABLE, 90, null, staffOrg, VehicleType.E_BIKE));
        vehicles.save(new Vehicle("OTHER-1", VehicleState.AVAILABLE, 90, null, Fixtures.OTHER_DEMO_CLIENT, VehicleType.E_BIKE));
        var admin= login("admin", "admin");

        createStaff(admin, "Carlos", "carlos@staff.test", "CLIENT_MANAGER", staffOrg)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId").value(staffOrg));
        setPassword(tokenSentTo("carlos@staff.test"), "his-own-secret").andExpect(status().isNoContent());

        var manager= login("carlos@staff.test", "his-own-secret");
        mvc.perform(get("/api/client/vehicles").session(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("SO-1"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void invalidStaffAccountsAreRefusedAndSendNoEmail() throws Exception {
        // Testa: que contas de staff inválidas são recusadas e não geram email nem conta.
        // Como: o admin tenta criar um gestor sem cliente, um gestor com cliente inexistente, um técnico com cliente e um admin; depois verifica cada email.
        // Espera: as quatro criações dão 400; para cada email não há mensagem enviada e findByEmail fica vazio.
        var admin= login("admin", "admin");

        createStaff(admin, "No Client", "noclient@staff.test", "CLIENT_MANAGER", null).andExpect(status().isBadRequest());
        createStaff(admin, "Bad Client", "badclient@staff.test", "CLIENT_MANAGER", "no-such-client")
                .andExpect(status().isBadRequest());
        createStaff(admin, "Tech", "techclient@staff.test", "TECHNICIAN", "staff-org").andExpect(status().isBadRequest());
        createStaff(admin, "Admin", "newadmin@staff.test", "ADMIN", null).andExpect(status().isBadRequest());

        for (var email : new String[] {"noclient@staff.test", "badclient@staff.test", "techclient@staff.test", "newadmin@staff.test"}) {
            assertThat(mailer.sentTo(email)).isEmpty();
            assertThat(accounts.findByEmail(email)).isEmpty();
        }
    }

    @Test
    void duplicateEmailIsRefused() throws Exception {
        // Testa: que um email já registado é recusado, mesmo escrito com maiúsculas diferentes.
        // Como: o admin cria o técnico dup@staff.test e depois tenta criar outro com DUP@staff.test.
        // Espera: a segunda criação dá 409 com message "The email dup@staff.test is already registered"; só um email enviado.
        var admin= login("admin", "admin");
        createStaff(admin, "Sofia", "dup@staff.test", "TECHNICIAN", null).andExpect(status().isCreated());

        createStaff(admin, "Other", "DUP@staff.test", "TECHNICIAN", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email dup@staff.test is already registered"));
        assertThat(mailer.sentTo("dup@staff.test")).hasSize(1);
    }

    @Test
    void onlyAnAdminCanCreateStaffAccounts() throws Exception {
        // Testa: que só um administrador cria contas de staff.
        // Como: cria um TECHNICIAN e um USER, tenta criar staff com a sessão de cada um e depois sem sessão.
        // Espera: os dois recebem 403; sem sessão recebem 401; a conta nope@only-admin.test não existe.
        activeAccount("tech@only-admin.test", Role.TECHNICIAN);
        activeAccount("user@only-admin.test", Role.USER);

        for (var email : new String[] {"tech@only-admin.test", "user@only-admin.test"}) {
            createStaff(login(email, "correct-horse"), "Nope", "nope@only-admin.test", "TECHNICIAN", null)
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nope\",\"email\":\"nope@only-admin.test\",\"role\":\"TECHNICIAN\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(accounts.findByEmail("nope@only-admin.test")).isEmpty();
    }

    @Test
    void deactivatedUserCannotLogInAndOpenSessionsStopWorking() throws Exception {
        // Testa: que uma conta desativada não consegue entrar e que a sessão aberta deixa de funcionar.
        // Como: cria um TECHNICIAN e faz login; o admin desativa-o por POST; tenta novo login e reutiliza a sessão antiga.
        // Espera: a desativação dá 200 com status DEACTIVATED; o login dá 401; a sessão antiga dá 401.
        var tech= activeAccount("tech@deactivate.test", Role.TECHNICIAN);
        var techSession= login("tech@deactivate.test", "correct-horse");
        mvc.perform(get("/api/technician/alerts").session(techSession)).andExpect(status().isOk());
        var admin= login("admin", "admin");

        mvc.perform(post("/api/admin/accounts/" + tech.id() + "/deactivate").with(csrf()).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));

        loginAttempt("tech@deactivate.test", "correct-horse").andExpect(status().isUnauthorized());
        mvc.perform(get("/api/technician/alerts").session(techSession)).andExpect(status().isUnauthorized());
    }

    @Test
    void pendingAccountDeactivatedBeforeSettingItsPasswordLosesItsLink() throws Exception {
        // Testa: que uma conta pendente desativada antes de definir a palavra-passe perde o link.
        // Como: o admin cria o técnico late, desativa-o, usa o token enviado por email para definir a palavra-passe e tenta entrar.
        // Espera: a definição de palavra-passe dá 410 e o login dá 401.
        var admin= login("admin", "admin");
        var created= createStaff(admin, "Late", "late@staff.test", "TECHNICIAN", null).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        var id= com.jayway.jsonpath.JsonPath.<String>read(created, "$.id");

        mvc.perform(post("/api/admin/accounts/" + id + "/deactivate").with(csrf()).session(admin)).andExpect(status().isOk());

        setPassword(tokenSentTo("late@staff.test"), "correct-horse").andExpect(status().isGone());
        loginAttempt("late@staff.test", "correct-horse").andExpect(status().isUnauthorized());
    }

    @Test
    void anAdminCannotDeactivateTheirOwnAccount() throws Exception {
        // Testa: que um administrador não pode desativar a própria conta.
        // Como: faz login como admin, obtém o id da própria conta pelo email e tenta desativá-la; depois pede o histórico de papéis.
        // Espera: a desativação dá 409; a sessão continua válida e GET /api/admin/role-changes dá 200.
        var admin= login("admin", "admin");
        var self= accounts.findByEmail("admin").orElseThrow();

        mvc.perform(post("/api/admin/accounts/" + self.id() + "/deactivate").with(csrf()).session(admin))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/admin/role-changes").session(admin)).andExpect(status().isOk());
    }
}

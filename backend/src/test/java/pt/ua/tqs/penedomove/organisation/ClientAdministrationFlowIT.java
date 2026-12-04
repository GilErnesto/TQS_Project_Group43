package pt.ua.tqs.penedomove.organisation;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
class ClientAdministrationFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private MockHttpSession admin;

    @BeforeEach
    void setUp() throws Exception {
        admin= login("admin", "admin");
    }

    private MockHttpSession login(String email, String password) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private static String body(String name, double commission) {
        return """
                {"name":"%s","type":"PARISH_COUNCIL","slaAvailabilityTargetPct":95,
                 "slaTicketTargetPct":90,"commissionPct":%s}""".formatted(name, commission);
    }

    private String register(String name) throws Exception {
        var response= mvc.perform(post("/api/admin/clients").with(csrf()).session(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(name, 10)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private String manager(String clientId) {
        var email= "manager-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        return email;
    }

    @Test
    void adminRegistersRenegotiatesAndRemovesAClientKeepingItsHistory() throws Exception {
        // Testa: o ciclo completo de um cliente pela API, criar, renegociar, remover e manter histórico.
        // Como: login do admin, cria cliente e gestor, altera a comissão para 12.5, remove e lê o histórico.
        // Espera: gestor perde acesso (401), cliente sai das listas e o histórico tem REMOVED, UPDATED e CREATED.
        var name= "Junta " + UUID.randomUUID();
        var id= register(name);
        var managerSession= login(manager(id), "correct-horse");

        mvc.perform(get("/api/clients")).andExpect(jsonPath("$[*].name", hasItem(name)));
        mvc.perform(put("/api/admin/clients/" + id).with(csrf()).session(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(name, 12.5)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commissionPct").value(12.5));
        mvc.perform(get("/api/client/vehicles").session(managerSession)).andExpect(status().isOk());

        mvc.perform(delete("/api/admin/clients/" + id).with(csrf()).session(admin)).andExpect(status().isNoContent());

        mvc.perform(get("/api/admin/clients/" + id).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/clients")).andExpect(jsonPath("$[*].name", not(hasItem(name))));
        mvc.perform(get("/api/client/vehicles").session(managerSession)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/client-changes").param("clientId", id).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].action", contains("REMOVED", "UPDATED", "CREATED")))
                .andExpect(jsonPath("$[0].before.commissionPct").value(12.5))
                .andExpect(jsonPath("$[1].before.commissionPct").value(10.0))
                .andExpect(jsonPath("$[2].changedBy").value("admin"));
    }

    @Test
    void removedClientCannotGetNewClientManagers() throws Exception {
        // Testa: que não se cria um gestor de cliente para um cliente já removido.
        // Como: cria e remove um cliente, depois pede POST /api/admin/accounts com role CLIENT_MANAGER para ele.
        // Espera: 400 Bad Request.
        var id= register("Junta " + UUID.randomUUID());
        mvc.perform(delete("/api/admin/clients/" + id).with(csrf()).session(admin)).andExpect(status().isNoContent());

        mvc.perform(post("/api/admin/accounts").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"email\":\"ana-%s@org.test\",\"role\":\"CLIENT_MANAGER\",\"clientId\":\"%s\"}"
                                .formatted(UUID.randomUUID(), id)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void clientWithAHubCannotBeRemoved() throws Exception {
        // Testa: que um cliente com hub não pode ser removido e continua visível.
        // Como: cria cliente, adiciona hub de capacidade 5 com Fixtures, tenta DELETE e depois faz GET.
        // Espera: 409 Conflict no DELETE e 200 OK no GET.
        var id= register("Junta " + UUID.randomUUID());
        new Fixtures(jdbc).hub(id, 5);

        mvc.perform(delete("/api/admin/clients/" + id).with(csrf()).session(admin)).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/clients/" + id).session(admin)).andExpect(status().isOk());
    }

    @Test
    void secondClientWithTheSameNameIsAConflict() throws Exception {
        // Testa: que dois clientes com o mesmo nome, sem distinguir maiúsculas, dão conflito.
        // Como: regista um cliente e depois outro com o mesmo nome em maiúsculas.
        // Espera: 409 Conflict no segundo registo.
        var name= "Junta " + UUID.randomUUID();
        register(name);

        mvc.perform(post("/api/admin/clients").with(csrf()).session(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(name.toUpperCase(), 10)))
                .andExpect(status().isConflict());
    }
}

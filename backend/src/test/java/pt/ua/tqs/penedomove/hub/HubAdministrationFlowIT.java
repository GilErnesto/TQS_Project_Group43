package pt.ua.tqs.penedomove.hub;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class HubAdministrationFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private MockHttpSession admin;
    private String client;

    @BeforeEach
    void setUp() throws Exception {
        client= new Fixtures(jdbc).client("Hub Flow Org " + UUID.randomUUID());
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn();
        admin= (MockHttpSession) result.getRequest().getSession(false);
    }

    private static String code(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private ResultActions create(String code, int capacity) throws Exception {
        return mvc.perform(post("/api/admin/hubs").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","clientId":"%s","name":"Centro","location":{"lat":40.6405,"lon":-8.6538},"capacity":%d}"""
                        .formatted(code, client, capacity)));
    }

    private ResultActions resize(String code, int capacity) throws Exception {
        return mvc.perform(put("/api/admin/hubs/" + code).with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Centro","location":{"lat":40.6405,"lon":-8.6538},"capacity":%d}""".formatted(capacity)));
    }

    private ResultActions registerVehicle(String hub) throws Exception {
        return mvc.perform(post("/api/admin/vehicles").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","type":"E_BIKE","model":"Riese 3","clientId":"%s","hubCode":"%s"}"""
                        .formatted(code("HV"), client, hub)));
    }

    private ResultActions remove(String code) throws Exception {
        return mvc.perform(delete("/api/admin/hubs/" + code).with(csrf()).session(admin));
    }

    @Test
    void adminCreatesResizesAndRemovesAnEmptyHubKeepingItsHistory() throws Exception {
        var hub= code("HF");

        create(hub, 1).andExpect(status().isCreated()).andExpect(jsonPath("$.vehicles").value(0));
        mvc.perform(get("/api/admin/hubs").param("clientId", client).session(admin))
                .andExpect(jsonPath("$[*].code", contains(hub)));
        resize(hub, 3).andExpect(status().isOk()).andExpect(jsonPath("$.capacity").value(3));
        remove(hub).andExpect(status().isNoContent());

        mvc.perform(get("/api/admin/hubs/" + hub).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/hub-changes").param("hubCode", hub).session(admin))
                .andExpect(jsonPath("$[*].action", contains("REMOVED", "UPDATED", "CREATED")))
                .andExpect(jsonPath("$[1].before.capacity").value(1))
                .andExpect(jsonPath("$[1].after.capacity").value(3))
                .andExpect(jsonPath("$[2].changedBy").value("admin"));
    }

    @Test
    void vehiclesNeverExceedTheCapacity() throws Exception {
        var hub= code("HF");
        create(hub, 2).andExpect(status().isCreated());
        registerVehicle(hub).andExpect(status().isCreated());
        registerVehicle(hub).andExpect(status().isCreated());

        registerVehicle(hub).andExpect(status().isConflict());
        resize(hub, 1).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/hubs/" + hub).session(admin)).andExpect(jsonPath("$.vehicles").value(2));
    }

    @Test
    void hubWithVehiclesCannotBeRemoved() throws Exception {
        var hub= code("HF");
        create(hub, 2).andExpect(status().isCreated());
        registerVehicle(hub).andExpect(status().isCreated());

        remove(hub).andExpect(status().isConflict());
    }

    @Test
    void removedHubTakesNoVehiclesAndKeepsItsCode() throws Exception {
        var hub= code("HF");
        create(hub, 2).andExpect(status().isCreated());
        remove(hub).andExpect(status().isNoContent());

        registerVehicle(hub).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Unknown hub"));
        create(hub, 2).andExpect(status().isConflict());
    }
}

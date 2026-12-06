package pt.ua.tqs.penedomove.vehicle;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class FleetFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private VehicleStateService telemetry;

    private MockHttpSession admin() throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void adminSeesTheFleetOfAClientWithSilentVehiclesHighlighted() throws Exception {
        // Testa: que o admin vê a frota de um cliente com o veículo sem telemetria assinalado como atrasado.
        // Como: cria cliente, hub e dois veículos por SQL, envia uma leitura e pede GET com clientId como admin.
        // Espera: o reportado fica AVAILABLE e sem atraso, o silencioso atrasado, e o filtro de tipo deixa só este.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Fleet Flow Org " + UUID.randomUUID());
        var hub= fixtures.hub(client, 5);
        var reporting= fixtures.vehicle(client, hub, "E_BIKE", "UNAVAILABLE");
        var silent= fixtures.vehicle(client, hub, "E_SCOOTER", "UNAVAILABLE");
        telemetry.handle(new TelemetryReading(reporting, Instant.now(), 90, 40.6405, -8.6538, hub, true, null));
        var session= admin();

        mvc.perform(get("/api/admin/vehicles").param("clientId", client).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", containsInAnyOrder(reporting, silent)))
                .andExpect(jsonPath("$[?(@.code == '%s')].state".formatted(reporting), contains("AVAILABLE")))
                .andExpect(jsonPath("$[?(@.code == '%s')].telemetryOverdue".formatted(reporting), contains(false)))
                .andExpect(jsonPath("$[?(@.code == '%s')].telemetryOverdue".formatted(silent), contains(true)))
                .andExpect(jsonPath("$[?(@.code == '%s')].hubCode".formatted(silent), contains(hub)));

        mvc.perform(get("/api/admin/vehicles").param("clientId", client).param("type", "E_SCOOTER").session(session))
                .andExpect(jsonPath("$[*].code", contains(silent)));
    }
}

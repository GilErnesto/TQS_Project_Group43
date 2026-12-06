package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class VehicleRegistrationFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private VehicleStateService telemetry;

    @Autowired
    private VehicleRepository vehicles;

    private MockHttpSession admin;
    private String client;
    private String hub;

    @BeforeEach
    void setUp() throws Exception {
        var fixtures= new Fixtures(jdbc);
        client= fixtures.client("Fleet Flow Org " + UUID.randomUUID());
        hub= fixtures.hub(client, 1);
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn();
        admin= (MockHttpSession) result.getRequest().getSession(false);
    }

    private static String code() {
        return "FL-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private ResultActions register(String code) throws Exception {
        return mvc.perform(post("/api/admin/vehicles").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"code":"%s","type":"E_BIKE","model":"Riese 3","clientId":"%s","hubCode":"%s"}"""
                        .formatted(code, client, hub)));
    }

    @Test
    void registeredVehicleBecomesAvailableWithItsFirstValidTelemetry() throws Exception {
        // Testa: um veículo registado fica UNAVAILABLE e passa a AVAILABLE com a primeira leitura válida.
        // Como: via HTTP cria um E_BIKE no hub da fixture e lê-o; depois envia uma leitura com bateria 80.
        // Espera: POST 201 com UNAVAILABLE, GET 200 com código em maiúsculas e hubCode, e AVAILABLE a 80% na base.
        var code= code();

        register(code).andExpect(status().isCreated()).andExpect(jsonPath("$.state").value("UNAVAILABLE"));
        mvc.perform(get("/api/admin/vehicles/" + code).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code.toUpperCase()))
                .andExpect(jsonPath("$.hubCode").value(hub));

        telemetry.handle(new TelemetryReading(code.toUpperCase(), Instant.now(), 80, 40.6405, -8.6538, hub, true, null));

        assertThat(vehicles.findById(code.toUpperCase())).hasValueSatisfying(vehicle -> {
            assertThat(vehicle.state()).isEqualTo(VehicleState.AVAILABLE);
            assertThat(vehicle.batteryPercent()).isEqualTo(80);
        });
    }

    @Test
    void duplicateIdentifierIsRefusedInAnyCase() throws Exception {
        // Testa: registar um código já existente com outra capitalização devolve 409 com mensagem própria.
        // Como: via HTTP regista um veículo e repete o POST com o mesmo código em minúsculas.
        // Espera: 201 no primeiro pedido e 409 com "A vehicle with this identifier already exists" no segundo.
        var code= code();
        register(code).andExpect(status().isCreated());

        register(code.toLowerCase())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle with this identifier already exists"));
    }

    @Test
    void fullHubRefusesAnotherVehicle() throws Exception {
        // Testa: um hub de capacidade 1 fica cheio com o primeiro veículo e recusa o segundo com 409.
        // Como: via HTTP com sessão de admin regista dois veículos com códigos novos no hub da fixture.
        // Espera: 201 no primeiro pedido e 409 com "The hub has no free space" no segundo.
        register(code()).andExpect(status().isCreated());

        register(code())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub has no free space"));
    }
}

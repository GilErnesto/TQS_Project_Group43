package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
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
class VehicleOperationsFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private VehicleStateService telemetry;

    @Autowired
    private VehicleRepository vehicles;

    private Fixtures fixtures;
    private MockHttpSession admin;
    private String client;
    private String hub;

    @BeforeEach
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Operations Flow Org " + UUID.randomUUID());
        hub= fixtures.hub(client, 5);
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isOk())
                .andReturn();
        admin= (MockHttpSession) result.getRequest().getSession(false);
    }

    private ResultActions changeState(String code, String state) throws Exception {
        return mvc.perform(post("/api/admin/vehicles/%s/state".formatted(code)).with(csrf()).session(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"%s\"}".formatted(state)));
    }

    private ResultActions move(String code, String hubCode) throws Exception {
        return mvc.perform(post("/api/admin/vehicles/%s/move".formatted(code)).with(csrf()).session(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(hubCode)));
    }

    @Test
    void retiredVehicleStaysRetiredAndKeepsItsHistory() throws Exception {
        // Testa: que um veículo reformado continua RETIRED, recusa mudanças manuais e telemetria e mantém o histórico.
        // Como: cria um veículo AVAILABLE, faz POST /retire, tenta AVAILABLE, envia telemetria com bateria 90 e lê o histórico.
        // Espera: retire dá 200 com RETIRED, AVAILABLE dá 409, a base de dados mantém RETIRED e o histórico mostra MANUAL do admin.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");

        mvc.perform(post("/api/admin/vehicles/%s/retire".formatted(bike)).with(csrf()).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"));
        changeState(bike, "AVAILABLE").andExpect(status().isConflict());
        telemetry.handle(new TelemetryReading(bike, Instant.now(), 90, 40.6405, -8.6538, hub, true, null));

        assertThat(vehicles.findById(bike)).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.RETIRED));
        mvc.perform(get("/api/admin/vehicles/%s/history".formatted(bike)).session(admin))
                .andExpect(jsonPath("$[0].to").value("RETIRED"))
                .andExpect(jsonPath("$[0].cause").value("MANUAL"))
                .andExpect(jsonPath("$[0].changedBy").value("admin"));
    }

    @Test
    void maintenanceBackToServiceWithLowBatteryWaitsAsUnavailable() throws Exception {
        // Testa: que um veículo em manutenção com bateria baixa volta a UNAVAILABLE quando o admin o liberta.
        // Como: cria um veículo em MAINTENANCE, põe a bateria a 10 por SQL e faz POST /state para AVAILABLE.
        // Espera: HTTP 200 e o campo state com o valor UNAVAILABLE.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        jdbc.sql("UPDATE vehicle SET battery_percent = 10 WHERE code = ?").param(bike).update();

        changeState(bike, "AVAILABLE").andExpect(status().isOk()).andExpect(jsonPath("$.state").value("UNAVAILABLE"));
    }

    @Test
    void vehicleCannotMoveToAnotherClientsHub() throws Exception {
        // Testa: que um veículo não pode ir para o hub de outro cliente e continua com o seu cliente e hub.
        // Como: cria um veículo AVAILABLE no hub do cliente e um hub de capacidade 1 de outro cliente; faz POST /move.
        // Espera: HTTP 409 com a mensagem "A vehicle can only be moved to a hub of its own client" e a base de dados mantém o cliente e o hub.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        var other= fixtures.client("Operations Flow Other " + UUID.randomUUID());
        var otherHub= fixtures.hub(other, 1);

        move(bike, otherHub).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle can only be moved to a hub of its own client"));
        assertThat(jdbc.sql("SELECT CAST(v.client_id AS text) FROM vehicle v WHERE v.code = ?").param(bike)
                .query(String.class).single()).isEqualTo(client);
        assertThat(jdbc.sql("SELECT h.code FROM vehicle v JOIN hub h ON h.id = v.hub_id WHERE v.code = ?").param(bike)
                .query(String.class).single()).isEqualTo(hub);
    }

    @Test
    void maintenanceVehicleReturnsToServiceAndItsOpenTicketIsClosed() throws Exception {
        // Testa: que devolver ao serviço um veículo em manutenção fecha também o seu ticket aberto.
        // Como: cria um veículo em MAINTENANCE com um ticket BLOCKING aberto e faz POST /state para AVAILABLE.
        // Espera: HTTP 200 com state AVAILABLE, e o ticket fica CLOSED com closed_at preenchido e billing FREE.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        fixtures.openTicket(bike, "BLOCKING", Instant.now().plus(Duration.ofHours(24)));

        changeState(bike, "AVAILABLE").andExpect(status().isOk()).andExpect(jsonPath("$.state").value("AVAILABLE"));

        var ticket= ticketOf(bike);
        assertThat(ticket).containsEntry("status", "CLOSED").containsEntry("billing", "FREE");
        assertThat(ticket.get("closed_at")).isNotNull();
    }

    @Test
    void retiringAVehicleClosesItsOpenTicket() throws Exception {
        // Testa: que retirar um veículo com ticket aberto fecha o ticket e deixa o veículo RETIRED.
        // Como: cria um veículo AVAILABLE com um ticket MINOR aberto e faz POST /retire.
        // Espera: HTTP 200 com state RETIRED, e o ticket fica CLOSED com closed_at preenchido.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        fixtures.openTicket(bike, "MINOR", Instant.now().plus(Duration.ofHours(72)));

        mvc.perform(post("/api/admin/vehicles/%s/retire".formatted(bike)).with(csrf()).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"));

        var ticket= ticketOf(bike);
        assertThat(ticket).containsEntry("status", "CLOSED");
        assertThat(ticket.get("closed_at")).isNotNull();
    }

    private Map<String, Object> ticketOf(String code) {
        return jdbc.sql("""
                        SELECT t.status, t.billing, t.closed_at
                        FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .param(code)
                .query()
                .singleRow();
    }

    @Test
    void vehicleInUseCannotBeMoved() throws Exception {
        // Testa: que um veículo em uso não pode ser movido para outro hub.
        // Como: cria um veículo IN_USE no hub do cliente e faz POST /move para um hub novo de capacidade 5.
        // Espera: HTTP 409.
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");

        move(bike, fixtures.hub(client, 5)).andExpect(status().isConflict());
    }
}

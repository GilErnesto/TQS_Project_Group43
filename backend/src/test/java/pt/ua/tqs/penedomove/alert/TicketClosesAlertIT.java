package pt.ua.tqs.penedomove.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class TicketClosesAlertIT {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TelemetryHandler telemetry;

    @Autowired
    private FaultAlertService alerts;

    private Fixtures fixtures;
    private String technician;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        technician= fixtures.technician();
    }

    @Test
    void ticketOpenedByHandClosesTheOpenAlertOfThatVehicle() throws Exception {
        // Testa: um ticket aberto à mão para o veículo deixa de deixar o alerta da avaria em aberto.
        // Como: leitura com falha cria o alerta; o técnico faz POST /api/technician/tickets para o mesmo veículo.
        // Espera: o alerta sai da lista de abertos e fica TICKETED com o id do ticket criado.
        var vehicle= fixtures.vehicle();
        telemetry.handle(new TelemetryReading(vehicle, NOW, 80, 40.64, -8.65, null, true, "BRAKE"));
        assertThat(openAlertsOf(vehicle)).hasSize(1);

        var ticketId= openTicket(vehicle);

        assertThat(openAlertsOf(vehicle)).isEmpty();
        var status= jdbc.sql("SELECT status FROM fault_alert WHERE vehicle_id = (SELECT id FROM vehicle WHERE code = ?)")
                .params(vehicle).query(String.class).single();
        var linked= jdbc.sql("SELECT CAST(ticket_id AS text) FROM fault_alert WHERE vehicle_id = (SELECT id FROM vehicle WHERE code = ?)")
                .params(vehicle).query(String.class).single();
        assertThat(status).isEqualTo("TICKETED");
        assertThat(linked).isEqualTo(ticketId);
    }

    @Test
    void ticketOfAnotherVehicleLeavesTheAlertOpen() throws Exception {
        // Testa: o ticket de um veículo não mexe nos alertas de outro.
        // Como: dois veículos com falha reportada; o técnico abre ticket só para o segundo.
        // Espera: o alerta do primeiro continua aberto e o do segundo fecha.
        var first= fixtures.vehicle();
        var second= fixtures.vehicle();
        telemetry.handle(new TelemetryReading(first, NOW, 80, 40.64, -8.65, null, true, "BRAKE"));
        telemetry.handle(new TelemetryReading(second, NOW, 80, 40.64, -8.65, null, true, "MOTOR"));

        openTicket(second);

        assertThat(openAlertsOf(first)).hasSize(1);
        assertThat(openAlertsOf(second)).isEmpty();
    }

    private java.util.List<FaultAlert> openAlertsOf(String vehicle) {
        return alerts.openAlerts().stream().filter(alert -> alert.vehicleId().equals(vehicle)).toList();
    }

    private String openTicket(String vehicle) throws Exception {
        var body= mvc.perform(post("/api/technician/tickets").with(csrf()).with(user(technician).roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"faultCode\":\"BRAKE\",\"severity\":\"BLOCKING\"}".formatted(vehicle)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }
}

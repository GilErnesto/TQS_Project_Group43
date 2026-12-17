package pt.ua.tqs.penedomove.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * NFR3 end to end: the position history of a trip stops pointing at the rider when the trip ends. Not transactional:
 * each test makes its own client, hubs, vehicle and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TelemetryUnlinkFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TelemetryHandler telemetry;

    @Test
    void endingTheTripUnlinksItsPositionHistory() throws Exception {
        // Testa: ao terminar a viagem, nenhuma leitura de telemetria do veículo continua ligada ao utilizador.
        // Como: inicia uma viagem por HTTP, envia duas leituras do veículo durante a viagem e termina-a no hub de destino.
        // Espera: antes de terminar as duas leituras têm trip_id; depois de terminar nenhuma tem trip_id e as duas continuam guardadas.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Unlink Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        var start= fixtures.hub(client, 10);
        var destination= fixtures.hub(client, 2);
        var vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        var accountId= fixtures.user();
        var email= Fixtures.emailOf(accountId);
        fixtures.paymentMethod(accountId);
        mvc.perform(post("/api/user/trips").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"vehicleCode\":\"%s\"}".formatted(start, vehicle)))
                .andExpect(status().isCreated());
        var now= Instant.now();
        telemetry.handle(new TelemetryReading(vehicle, now, 80, 40.64, -8.65, start, false, null));
        telemetry.handle(new TelemetryReading(vehicle, now.plusSeconds(5), 79, 40.65, -8.66, start, false, null));
        assertThat(linkedReadings(vehicle)).isEqualTo(2);

        mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(destination)))
                .andExpect(status().isOk());

        assertThat(linkedReadings(vehicle)).isZero();
        assertThat(storedReadings(vehicle)).isEqualTo(2);
    }

    private long linkedReadings(String vehicle) {
        return jdbc.sql("""
                SELECT count(*) FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id
                WHERE v.code = ? AND r.trip_id IS NOT NULL""")
                .params(vehicle).query(Long.class).single();
    }

    private long storedReadings(String vehicle) {
        return jdbc.sql("SELECT count(*) FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?")
                .params(vehicle).query(Long.class).single();
    }
}

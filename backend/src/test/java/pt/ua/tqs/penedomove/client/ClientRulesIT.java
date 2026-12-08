package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US8.6 through HTTP and the real database: the client manager changes the rules, new bookings use them at once and
 * the ones already made keep theirs (BR16). Not transactional: each test makes its own client, hubs and accounts.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClientRulesIT {

    private static final String NEW_RULES= """
            {"maxDurationMinutes":90,"overtimeRatePerMinute":0.50,"noShowFee":3.00,
             "rates":[{"vehicleType":"E_SCOOTER","userProfile":"TOURIST","pricePerMinute":0.30}]}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String manager;
    private String start;
    private String destination;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Rules Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST", "E_BIKE:TOURIST");
        manager= fixtures.manager(client);
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 10);
    }

    private ResultActions putRules(String body) throws Exception {
        return mvc.perform(put("/api/client/rules").with(csrf()).with(user(manager).roles("CLIENT_MANAGER"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** A new user with a payment method; returns their email. */
    private String rider() {
        var account= fixtures.user();
        fixtures.paymentMethod(account);
        return Fixtures.emailOf(account);
    }

    private ResultActions book(String email, String vehicle) throws Exception {
        return mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(vehicle)));
    }

    /** Starts the booked trip, moves its start 30 minutes back and ends it; returns the end's answer. */
    private ResultActions ride30Minutes(String email) throws Exception {
        mvc.perform(post("/api/user/trips").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(start)))
                .andExpect(status().isCreated());
        jdbc.sql("""
                UPDATE trip SET started_at = now() - interval '30 minutes' + interval '5 seconds'
                WHERE account_id = (SELECT id FROM account WHERE email = ?) AND status = 'ACTIVE'""")
                .params(email).update();
        return mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(destination)));
    }

    @Test
    void theManagerChangesTheRulesAndANewVersionIsKept() throws Exception {
        // Testa: AC da US8.6, de ponta a ponta.
        // Como: o gestor vê as regras (120 min, 0.40 €/min extra, 0.15 €/min) e envia novas.
        // Espera: o GET seguinte mostra as novas; a versão antiga fica fechada e a nova tem o gestor como autor.
        mvc.perform(get("/api/client/rules").with(user(manager).roles("CLIENT_MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxDurationMinutes").value(120))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.40))
                .andExpect(jsonPath("$.rates.length()").value(2))
                .andExpect(jsonPath("$.rates[0].pricePerMinute").value(0.15));

        putRules(NEW_RULES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxDurationMinutes").value(90));

        mvc.perform(get("/api/client/rules").with(user(manager).roles("CLIENT_MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.50))
                .andExpect(jsonPath("$.noShowFee").value(3.00))
                .andExpect(jsonPath("$.rates.length()").value(1))
                .andExpect(jsonPath("$.rates[0].vehicleType").value("E_SCOOTER"))
                .andExpect(jsonPath("$.rates[0].pricePerMinute").value(0.30));
        var versions= jdbc.sql("""
                        SELECT (valid_to IS NULL) || ' ' || coalesce(a.email, '-')
                        FROM rule_set r LEFT JOIN account a ON a.id = r.created_by
                        WHERE r.client_id = ? ORDER BY r.valid_from""")
                .params(UUID.fromString(client)).query(String.class).list();
        assertThat(versions).containsExactly("false -", "true " + manager);
    }

    @Test
    void aTripKeepsTheRulesItWasBookedWith() throws Exception {
        // Testa: BR16, a viagem paga com as regras em vigor quando foi reservada.
        // Como: a Ana reserva uma trotinete a 0.15 €/min; o gestor passa o preço a 0.30 €/min; a Ana viaja 30 min.
        // Espera: a Ana paga 4.50 €; o Bruno, que reserva depois da mudança, paga 9.00 € pelos mesmos 30 min.
        var ana= rider();
        book(ana, fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE")).andExpect(status().isCreated());

        putRules(NEW_RULES).andExpect(status().isOk());

        ride30Minutes(ana).andExpect(status().isOk()).andExpect(jsonPath("$.finalAmount").value(4.50));
        var bruno= rider();
        book(bruno, fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE")).andExpect(status().isCreated());
        ride30Minutes(bruno).andExpect(status().isOk()).andExpect(jsonPath("$.finalAmount").value(9.00));
    }

    @Test
    void aVehicleTypeNoLongerPermittedCannotBeBooked() throws Exception {
        // Testa: as novas permissões valem logo para novas reservas.
        // Como: as novas regras só têm preço para trotinetes; um turista tenta reservar uma bicicleta.
        // Espera: a reserva é recusada.
        putRules(NEW_RULES).andExpect(status().isOk());

        var status= book(rider(), fixtures.vehicle(client, start, "E_BIKE", "AVAILABLE")).andReturn().getResponse()
                .getStatus();
        assertThat(status).isBetween(400, 499);
    }

    @Test
    void invalidRulesChangeNothing() throws Exception {
        // Testa: regras inválidas são recusadas sem criar versão.
        // Como: duração máxima 0.
        // Espera: 400 com a mensagem; o cliente continua com uma só versão.
        putRules(NEW_RULES.replace("\"maxDurationMinutes\":90", "\"maxDurationMinutes\":0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The maximum duration must be between 1 and 1440 minutes."));
        assertThat(jdbc.sql("SELECT count(*) FROM rule_set WHERE client_id = ?")
                .params(UUID.fromString(client)).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void anotherClientsRulesAreNotTouched() throws Exception {
        // Testa: o gestor só muda as regras do seu cliente.
        // Como: outro cliente com regras; o gestor muda as suas.
        // Espera: o outro cliente continua com a mesma versão, ainda em vigor.
        var other= fixtures.client("Other Rules Org " + UUID.randomUUID());
        fixtures.permissions(other, "E_BIKE:TOURIST");

        putRules(NEW_RULES).andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT count(*) || ' ' || count(valid_to) FROM rule_set WHERE client_id = ?")
                .params(UUID.fromString(other)).query(String.class).single()).isEqualTo("1 0");
    }
}

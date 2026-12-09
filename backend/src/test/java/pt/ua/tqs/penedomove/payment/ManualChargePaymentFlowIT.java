package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * Paying by hand a charge that the automatic collection (US4.2) could not take, through HTTP and the real database
 * (US4.3). The user's card is one that the sandbox registers but refuses to charge, so the trip's charge stays
 * pending. Not transactional: each test makes its own client, hubs, vehicles and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ManualChargePaymentFlowIT {

    private static final String REFUSING_CARD= """
            {"type":"CARD","cardNumber":"4000000000000341","expiryMonth":12,"expiryYear":2030,"cvc":"123"}""";
    private static final String GOOD_CARD= """
            {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":12,"expiryYear":2030,"cvc":"123"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String start;
    private String client;
    private String email;
    private String chargeId;

    @BeforeEach
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Manual Charge Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        start= fixtures.hub(client, 10);
        var destination= fixtures.hub(client, 5);
        var vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        var accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
        useCard(REFUSING_CARD);
        mvc.perform(as(post("/api/user/bookings")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\"}".formatted(vehicle)))
                .andExpect(status().isCreated());
        mvc.perform(as(post("/api/user/trips")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(start)))
                .andExpect(status().isCreated());
        jdbc.sql("""
                UPDATE trip SET started_at = now() - make_interval(mins => 30) + interval '5 seconds'
                WHERE account_id = ?""").params(UUID.fromString(accountId)).update();
        mvc.perform(as(post("/api/user/trips/current/end")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(destination)))
                .andExpect(status().isOk());
        var list= mvc.perform(as(get("/api/user/charges"))).andReturn().getResponse().getContentAsString();
        chargeId= JsonPath.read(list, "$[0].id");
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(email).roles("USER"));
    }

    private void useCard(String json) throws Exception {
        mvc.perform(as(put("/api/user/payment-method")).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());
    }

    private ResultActions pay(String id) throws Exception {
        return mvc.perform(as(post("/api/user/charges/%s/pay".formatted(id))));
    }

    private ResultActions bookAnother() throws Exception {
        var other= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        return mvc.perform(as(post("/api/user/bookings")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCode\":\"%s\"}".formatted(other)));
    }

    private int attempts(String status) {
        return jdbc.sql("SELECT count(*) FROM payment_attempt WHERE charge_id = ? AND status = ?")
                .params(UUID.fromString(chargeId), status).query(Integer.class).single();
    }

    @Test
    void theTripTheCardRefusedIsListedAsOwedWithItsAmountAndDeadline() throws Exception {
        // Testa: AC1 da US4.3, o que está por pagar aparece com o valor.
        // Como: viagem de 30 min a 0.15 € terminada; a cobrança automática foi recusada pelo cartão.
        // Espera: uma cobrança TRIP PENDING de 4.50 € com a viagem e o prazo de pagamento.
        mvc.perform(as(get("/api/user/charges")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kind").value("TRIP"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].amount").value(4.50))
                .andExpect(jsonPath("$[0].tripId").isNotEmpty())
                .andExpect(jsonPath("$[0].dueAt").isNotEmpty());
    }

    @Test
    void payingWithAnotherCardSettlesTheChargeAndLetsTheUserBookAgain() throws Exception {
        // Testa: AC2 e AC3 da US4.3 e BR8, repetir o pagamento recusado e desbloquear.
        // Como: com a dívida a reserva falha; pagar com o mesmo cartão é recusado; troca de cartão e paga.
        // Espera: 409 antes; 422 com a cobrança ainda PENDING; depois 200 PAID, lista vazia e a reserva dá 201.
        bookAnother()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have a charge to pay. Pay it before booking or starting a trip."));

        pay(chargeId)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("The payment was refused. Try again or change the payment method."));
        var after= jdbc.sql("SELECT status FROM charge WHERE id = ?")
                .params(UUID.fromString(chargeId)).query(String.class).single();
        assertThat(after).isEqualTo("PENDING");
        assertThat(attempts("REFUSED")).isEqualTo(2);

        useCard(GOOD_CARD);
        pay(chargeId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));

        assertThat(attempts("SUCCEEDED")).isEqualTo(1);
        mvc.perform(as(get("/api/user/charges"))).andExpect(jsonPath("$.length()").value(0));
        bookAnother().andExpect(status().isCreated());
    }

    @Test
    void aChargeThatBecameUnpaidCanStillBePaid() throws Exception {
        // Testa: BR8, passada a janela de pagamento a cobrança fica UNPAID e continua a poder ser paga.
        // Como: a cobrança passa a UNPAID, o utilizador troca de cartão e paga.
        // Espera: 200 PAID e a conta fica livre.
        jdbc.sql("UPDATE charge SET status = 'UNPAID' WHERE id = ?").params(UUID.fromString(chargeId)).update();
        useCard(GOOD_CARD);

        pay(chargeId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));

        mvc.perform(as(get("/api/user/charges"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aChargeCannotBePaidTwiceNorByAnotherUser() throws Exception {
        // Testa: uma cobrança paga só uma vez e só pelo dono.
        // Como: outro utilizador tenta pagar a cobrança; o dono paga duas vezes.
        // Espera: 404 para o outro; para o dono 200 e depois 404, com uma única tentativa bem sucedida.
        useCard(GOOD_CARD);
        var intruder= fixtures.user();
        mvc.perform(post("/api/user/charges/%s/pay".formatted(chargeId)).with(csrf())
                        .with(user(Fixtures.emailOf(intruder)).roles("USER")))
                .andExpect(status().isNotFound());

        pay(chargeId).andExpect(status().isOk());
        pay(chargeId).andExpect(status().isNotFound());

        assertThat(attempts("SUCCEEDED")).isEqualTo(1);
    }
}

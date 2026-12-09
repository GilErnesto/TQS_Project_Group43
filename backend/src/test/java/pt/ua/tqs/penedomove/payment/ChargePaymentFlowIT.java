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
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * Paying a trip after it ended, through HTTP and the real database: the user owes the trip, cannot book, pays, and can
 * book again. Not transactional: each test makes its own client, hubs, vehicles and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(RecordingPaymentGatewayConfiguration.class)
class ChargePaymentFlowIT {

    private static final String CARD_JSON= """
            {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":12,"expiryYear":2030,"cvc":"123"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RecordingPaymentGateway gateway;

    private Fixtures fixtures;
    private String start;
    private String destination;
    private String accountId;
    private String email;
    private String chargeId;

    @BeforeEach
    void setUp() throws Exception {
        gateway.reset();
        fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Charge Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 5);
        var vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
        mvc.perform(as(put("/api/user/payment-method")).contentType(MediaType.APPLICATION_JSON).content(CARD_JSON))
                .andExpect(status().isOk());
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

    private ResultActions pay(String id) throws Exception {
        return mvc.perform(as(post("/api/user/charges/%s/pay".formatted(id))));
    }

    private ResultActions bookAnother() throws Exception {
        var other= fixtures.vehicle(jdbc.sql("SELECT client_id::text FROM hub WHERE code = ?").params(start)
                .query(String.class).single(), start, "E_SCOOTER", "AVAILABLE");
        return mvc.perform(as(post("/api/user/bookings")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCode\":\"%s\"}".formatted(other)));
    }

    @Test
    void theEndedTripIsListedAsOwedWithItsAmountAndDeadline() throws Exception {
        // Testa: AC1 da US4.3, o que está por pagar aparece com o valor.
        // Como: viagem de 30 min a 0.15 € terminada e não paga; lista as cobranças.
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
    void payingSettlesTheChargeAndLetsTheUserBookAgain() throws Exception {
        // Testa: AC3 da US4.3 e BR8, pagar desbloqueia.
        // Como: tenta reservar com a dívida, paga, volta a tentar.
        // Espera: 409 antes; depois de pagar 200 PAID, o gateway cobrou 4.50 €, a lista fica vazia e a reserva dá 201.
        bookAnother()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have a charge to pay. Pay it before booking or starting a trip."));

        pay(chargeId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));

        assertThat(gateway.charged()).hasSize(1);
        assertThat(gateway.charged().get(0)).isEqualByComparingTo(new BigDecimal("4.50"));
        mvc.perform(as(get("/api/user/charges"))).andExpect(jsonPath("$.length()").value(0));
        var attempt= jdbc.sql("SELECT status FROM payment_attempt WHERE charge_id = ?")
                .params(UUID.fromString(chargeId)).query(String.class).single();
        assertThat(attempt).isEqualTo("SUCCEEDED");
        bookAnother().andExpect(status().isCreated());
    }

    @Test
    void aDeclinedPaymentKeepsTheChargeAndALaterRetryWorks() throws Exception {
        // Testa: AC2 da US4.3, repetir o pagamento que falhou.
        // Como: o fornecedor recusa a primeira cobrança; depois aceita.
        // Espera: 422 e cobrança ainda PENDING com uma tentativa REFUSED; na segunda tentativa 200 PAID.
        gateway.declineCharges();

        pay(chargeId)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("The payment was refused. Try again or change the payment method."));

        var after= jdbc.sql("SELECT status FROM charge WHERE id = ?")
                .params(UUID.fromString(chargeId)).query(String.class).single();
        assertThat(after).isEqualTo("PENDING");
        var refused= jdbc.sql("SELECT count(*) FROM payment_attempt WHERE charge_id = ? AND status = 'REFUSED'")
                .params(UUID.fromString(chargeId)).query(Integer.class).single();
        assertThat(refused).isEqualTo(1);

        gateway.reset();
        pay(chargeId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    void aChargeCannotBePaidTwiceNorByAnotherUser() throws Exception {
        // Testa: uma cobrança paga só uma vez e só pelo dono.
        // Como: outro utilizador tenta pagar a cobrança; o dono paga duas vezes.
        // Espera: 404 para o outro; para o dono 200 e depois 404, com uma única cobrança no gateway.
        var intruder= fixtures.user();
        mvc.perform(post("/api/user/charges/%s/pay".formatted(chargeId)).with(csrf())
                        .with(user(Fixtures.emailOf(intruder)).roles("USER")))
                .andExpect(status().isNotFound());

        pay(chargeId).andExpect(status().isOk());
        pay(chargeId).andExpect(status().isNotFound());

        assertThat(gateway.charged()).hasSize(1);
    }
}

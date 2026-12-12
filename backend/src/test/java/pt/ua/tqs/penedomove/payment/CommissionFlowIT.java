package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
 * The commission of US4.4 through HTTP and the real database: a 4.50 € trip with a client that pays 12.5 %. Not
 * transactional, since charges are collected after the trip's transaction commits: each test makes its own data.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CommissionFlowIT {

    private static final String REFUSING_CARD= "4000000000000341";
    private static final String GOOD_CARD= "4242424242424242";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private String account;
    private String start;
    private String destination;
    private String vehicle;

    @BeforeEach
    void setUp() {
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Commission Org " + UUID.randomUUID());
        jdbc.sql("UPDATE client SET commission_pct = 12.5 WHERE id = ?").params(UUID.fromString(client)).update();
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 5);
        vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        account= fixtures.user();
    }

    private MockHttpServletRequestBuilder asRider(MockHttpServletRequestBuilder request) {
        return request.with(csrf()).with(user(Fixtures.emailOf(account)).roles("USER"));
    }

    private void useCard(String number) throws Exception {
        mvc.perform(asRider(put("/api/user/payment-method")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"CARD","cardNumber":"%s","expiryMonth":12,"expiryYear":2030,"cvc":"123"}"""
                        .formatted(number)))
                .andExpect(status().isOk());
    }

    private ResultActions refund(String chargeId) throws Exception {
        return mvc.perform(post("/api/admin/charges/%s/refund".formatted(chargeId)).with(csrf())
                .with(user("admin@penedomove.test").roles("ADMIN")));
    }

    /** A 30 minute trip at 0.15 € per minute; returns the id of its charge. */
    private String ride() throws Exception {
        mvc.perform(asRider(post("/api/user/bookings")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\"}".formatted(vehicle)))
                .andExpect(status().isCreated());
        mvc.perform(asRider(post("/api/user/trips")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(start)))
                .andExpect(status().isCreated());
        jdbc.sql("""
                UPDATE trip SET started_at = now() - make_interval(mins => 30) + interval '5 seconds'
                WHERE account_id = ?""").params(UUID.fromString(account)).update();
        mvc.perform(asRider(post("/api/user/trips/current/end")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(destination)))
                .andExpect(status().isOk());
        return jdbc.sql("SELECT id::text FROM charge WHERE account_id = ?").params(UUID.fromString(account))
                .query(String.class).single();
    }

    private List<String> shares(String chargeId) {
        return jdbc.sql("""
                        SELECT concat_ws(' ', gross, commission_pct, commission_amount, client_net,
                                         CASE WHEN reversed_at IS NULL THEN 'kept' ELSE 'reversed' END)
                        FROM revenue_share WHERE charge_id = ?""")
                .params(UUID.fromString(chargeId)).query(String.class).list();
    }

    private String statusOf(String chargeId) {
        return jdbc.sql("SELECT status FROM charge WHERE id = ?").params(UUID.fromString(chargeId))
                .query(String.class).single();
    }

    @Test
    void aTripPaidAutomaticallyLeavesItsCommission() throws Exception {
        // Testa: AC1, a viagem paga automaticamente grava a comissão e o líquido.
        // Como: viagem de 4.50 € com um cartão que a sandbox aceita.
        // Espera: PAID, com 0.56 de comissão (12.5 %) e 3.94 líquidos.
        useCard(GOOD_CARD);

        var charge= ride();

        assertThat(statusOf(charge)).isEqualTo("PAID");
        assertThat(shares(charge)).containsExactly("4.50 12.50 0.56 3.94 kept");
    }

    @Test
    void aRefusedPaymentLeavesNoCommissionUntilItIsPaidByHand() throws Exception {
        // Testa: AC2, um pagamento falhado não gera comissão; pago à mão, já gera.
        // Como: o cartão recusa a cobrança; o utilizador muda de cartão e paga.
        // Espera: nada gravado no início; depois a comissão.
        useCard(REFUSING_CARD);
        var charge= ride();
        assertThat(statusOf(charge)).isEqualTo("PENDING");
        assertThat(shares(charge)).isEmpty();
        refund(charge).andExpect(status().isConflict());

        useCard(GOOD_CARD);
        mvc.perform(asRider(post("/api/user/charges/%s/pay".formatted(charge)))).andExpect(status().isOk());

        assertThat(shares(charge)).containsExactly("4.50 12.50 0.56 3.94 kept");
    }

    @Test
    void refundingReversesTheCommissionOnceAndLeavesTheUserOwingNothing() throws Exception {
        // Testa: AC3, a devolução reverte a comissão.
        // Como: o administrador devolve duas vezes uma viagem paga.
        // Espera: 200 e REFUNDED com a comissão revertida; à segunda 409; o utilizador não fica a dever nada.
        useCard(GOOD_CARD);
        var charge= ride();

        refund(charge).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"))
                .andExpect(jsonPath("$.amount").value(4.50));

        assertThat(statusOf(charge)).isEqualTo("REFUNDED");
        assertThat(shares(charge)).containsExactly("4.50 12.50 0.56 3.94 reversed");
        refund(charge).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The charge was already refunded."));
        mvc.perform(asRider(get("/api/user/charges"))).andExpect(jsonPath("$.length()").value(0));
    }
}

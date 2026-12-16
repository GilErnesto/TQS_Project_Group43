package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/** US8.7 through HTTP and the real database: what an organisation earned in a month. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClientRevenueIT {

    private static final Instant NOVEMBER= Instant.parse("2026-11-10T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String rider;
    private Org org;

    private record Org(String client, String hub, String vehicle) {
    }

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        rider= fixtures.user();
        org= newOrg();
    }

    private Org newOrg() {
        var client= fixtures.client("Revenue " + UUID.randomUUID());
        fixtures.commission(client, 10);
        var hub= fixtures.hub(client, 10);
        return new Org(client, hub, fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE"));
    }

    private String charge(Org of, Instant at, String amount, String status) {
        var trip= fixtures.endedTrip(of.vehicle(), of.hub(), rider, at.minusSeconds(1200), at);
        return fixtures.tripCharge(rider, trip, at, amount, status);
    }

    private void paid(Org of, Instant at, String gross, String commission) {
        fixtures.revenueShare(charge(of, at, gross, "PAID"), of.client(), at, gross, commission, null);
    }

    private ResultActions november(Org of) throws Exception {
        return mvc.perform(get("/api/client/revenue").param("month", "2026-11")
                .with(user(fixtures.manager(of.client())).roles("CLIENT_MANAGER")));
    }

    @Test
    void theMonthAddsUpThePaidChargesWithTheirCommission() throws Exception {
        // Testa: AC1, por mês, total cobrado, comissão e líquido.
        // Como: duas viagens pagas em novembro, de 10.00 e 5.55, com 1.00 e 0.56 de comissão.
        // Espera: 15.55 cobrados, 1.56 de comissão, 13.99 líquidos, 2 pagamentos e 10 % de comissão atual.
        paid(org, NOVEMBER, "10.00", "1.00");
        paid(org, NOVEMBER.plusSeconds(3600), "5.55", "0.56");

        november(org).andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-11"))
                .andExpect(jsonPath("$.commissionPct").value(10.00))
                .andExpect(jsonPath("$.paidCharges").value(2))
                .andExpect(jsonPath("$.totalCharged").value(15.55))
                .andExpect(jsonPath("$.commission").value(1.56))
                .andExpect(jsonPath("$.net").value(13.99))
                .andExpect(jsonPath("$.unpaid", hasSize(0)));
    }

    @Test
    void unpaidChargesAreListedApartAndCarryNoCommission() throws Exception {
        // Testa: AC2, só o que foi pago tem comissão; as viagens por pagar aparecem à parte.
        // Como: uma viagem paga de 10.00, uma UNPAID de 4.50 e uma taxa de no-show PENDING de 4.00.
        // Espera: total 10.00 e comissão 1.00; por pagar 8.50, com a viagem e a taxa por ordem.
        paid(org, NOVEMBER, "10.00", "1.00");
        charge(org, NOVEMBER.plusSeconds(3600), "4.50", "UNPAID");
        fixtures.noShowFee(rider, org.vehicle(), org.hub(), NOVEMBER.plusSeconds(7200), "4.00", "PENDING");

        november(org).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCharged").value(10.00))
                .andExpect(jsonPath("$.commission").value(1.00))
                .andExpect(jsonPath("$.unpaidTotal").value(8.50))
                .andExpect(jsonPath("$.unpaid[*].kind", contains("TRIP", "NO_SHOW")))
                .andExpect(jsonPath("$.unpaid[*].status", contains("UNPAID", "PENDING")))
                .andExpect(jsonPath("$.unpaid[*].vehicleCode", contains(org.vehicle(), org.vehicle())));
    }

    @Test
    void theManagerSeesOnlyTheirOwnOrganisation() throws Exception {
        // Testa: AC3, o gestor só vê os números da sua organização.
        // Como: outra organização com uma viagem paga e outra por pagar no mesmo mês.
        // Espera: o gestor da primeira vê tudo a zero; o da segunda vê os seus valores.
        var other= newOrg();
        paid(other, NOVEMBER, "20.00", "2.00");
        charge(other, NOVEMBER, "7.00", "UNPAID");

        november(org).andExpect(jsonPath("$.totalCharged").value(0.00))
                .andExpect(jsonPath("$.paidCharges").value(0))
                .andExpect(jsonPath("$.unpaid", hasSize(0)));
        november(other).andExpect(jsonPath("$.totalCharged").value(20.00))
                .andExpect(jsonPath("$.unpaid", hasSize(1)));
    }

    @Test
    void theMonthStartsAndEndsAtMidnight() throws Exception {
        // Testa: cada valor entra no seu mês, com os limites à meia-noite de Lisboa.
        // Como: pagamentos e dívidas no primeiro e no último segundo de novembro, e um segundo fora de cada lado.
        // Espera: só os de dentro de novembro contam.
        var first= Instant.parse("2026-11-01T00:00:00Z");
        var after= Instant.parse("2026-12-01T00:00:00Z");
        for (var at : new Instant[] {first, after.minusSeconds(1)}) {
            paid(org, at, "1.00", "0.10");
            charge(org, at, "2.00", "UNPAID");
        }
        for (var at : new Instant[] {first.minusSeconds(1), after}) {
            paid(org, at, "50.00", "5.00");
            charge(org, at, "60.00", "UNPAID");
        }

        november(org).andExpect(jsonPath("$.totalCharged").value(2.00))
                .andExpect(jsonPath("$.unpaidTotal").value(4.00));
    }

    @Test
    void refundedChargesAreLeftOut() throws Exception {
        // Testa: uma cobrança devolvida deixa de contar e não fica por pagar.
        // Como: uma viagem de 10.00 paga e outra de 30.00 devolvida.
        // Espera: total 10.00, 1 pagamento e nada por pagar.
        paid(org, NOVEMBER, "10.00", "1.00");
        var refunded= charge(org, NOVEMBER, "30.00", "REFUNDED");
        fixtures.revenueShare(refunded, org.client(), NOVEMBER, "30.00", "3.00", NOVEMBER.plusSeconds(60));

        november(org).andExpect(jsonPath("$.totalCharged").value(10.00))
                .andExpect(jsonPath("$.paidCharges").value(1))
                .andExpect(jsonPath("$.unpaid", hasSize(0)));
    }
}

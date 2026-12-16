package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcOpenChargesIT {

    private static final Instant CREATED= Instant.parse("2026-12-09T09:40:00Z");
    private static final Instant DUE= Instant.parse("2026-12-09T10:10:00Z");
    private static final Instant PAID_AT= Instant.parse("2026-12-09T09:50:00Z");

    @Autowired
    private ChargeRepository charges;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String account;
    private String tripId;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        account= fixtures.user();
        var vehicle= fixtures.vehicle();
        tripId= fixtures.endedTrip(vehicle, Fixtures.DEMO_HUB, account, CREATED.minusSeconds(900), CREATED);
    }

    private String tripCharge(String amount) {
        return charges.add(new NewCharge(account, ChargeKind.TRIP, tripId, null, new BigDecimal(amount), CREATED, DUE));
    }

    private String statusOf(String chargeId) {
        return jdbc.sql("SELECT status || ' ' || (paid_at IS NOT NULL) FROM charge WHERE id = ?")
                .params(UUID.fromString(chargeId)).query(String.class).single();
    }

    @Test
    void openChargesAreReadBackAsStored() {
        // Testa: listar as cobranças em aberto de uma conta.
        // Como: guarda uma cobrança de viagem pendente.
        // Espera: lista com essa cobrança, tipo TRIP, estado PENDING, valor, datas e a viagem.
        var id= tripCharge("4.50");

        assertThat(charges.open(account)).containsExactly(
                new OpenCharge(id, ChargeKind.TRIP, tripId, null, new BigDecimal("4.50"), ChargeStatus.PENDING, CREATED, DUE));
    }

    @Test
    void anotherAccountSeesNoneOfIt() {
        // Testa: isolamento entre contas.
        // Como: outra conta consulta as cobranças em aberto.
        // Espera: lista vazia.
        tripCharge("4.50");

        assertThat(charges.open(fixtures.user())).isEmpty();
    }

    @Test
    void unpaidChargesAreStillOpen() {
        // Testa: cobranças UNPAID (fora da janela de 30 min) continuam a pagar.
        // Como: marca a cobrança como UNPAID diretamente na base.
        // Espera: continua na lista com estado UNPAID.
        var id= tripCharge("4.50");
        jdbc.sql("UPDATE charge SET status = 'UNPAID' WHERE id = ?").params(UUID.fromString(id)).update();

        assertThat(charges.open(account)).extracting(OpenCharge::status).containsExactly(ChargeStatus.UNPAID);
    }

    @Test
    void paidAndRefundedChargesAreNotOpen() {
        // Testa: só o que falta pagar aparece.
        // Como: uma cobrança paga e outra devolvida.
        // Espera: lista vazia.
        var paid= tripCharge("4.50");
        var refunded= tripCharge("1.00");
        jdbc.sql("UPDATE charge SET status = 'PAID', paid_at = now() WHERE id = ?").params(UUID.fromString(paid)).update();
        jdbc.sql("UPDATE charge SET status = 'REFUNDED' WHERE id = ?").params(UUID.fromString(refunded)).update();

        assertThat(charges.open(account)).isEmpty();
    }

    @Test
    void settlingAPendingChargeMarksItPaidAndUnblocksTheAccount() {
        // Testa: liquidar uma cobrança pendente.
        // Como: guarda uma cobrança, liquida-a e consulta de novo.
        // Espera: sem cobranças em aberto, hasOpenCharges falso e estado PAID com paid_at guardado.
        var id= tripCharge("4.50");
        assertThat(charges.hasOpenCharges(account)).isTrue();

        charges.settle(id, PAID_AT);

        assertThat(charges.open(account)).isEmpty();
        assertThat(charges.hasOpenCharges(account)).isFalse();
        assertThat(statusOf(id)).isEqualTo("PAID true");
    }

    @Test
    void settlingAnUnpaidChargeMarksItPaid() {
        // Testa: BR8, quem ficou com a cobrança UNPAID pode saldá-la.
        // Como: a cobrança passa a UNPAID e é liquidada.
        // Espera: estado PAID.
        var id= tripCharge("4.50");
        jdbc.sql("UPDATE charge SET status = 'UNPAID' WHERE id = ?").params(UUID.fromString(id)).update();

        charges.settle(id, PAID_AT);

        assertThat(statusOf(id)).isEqualTo("PAID true");
    }

    @Test
    void settlingARefundedChargeChangesNothing() {
        // Testa: uma cobrança devolvida não volta a ficar paga.
        // Como: a cobrança está REFUNDED e é liquidada.
        // Espera: continua REFUNDED.
        var id= tripCharge("4.50");
        jdbc.sql("UPDATE charge SET status = 'REFUNDED' WHERE id = ?").params(UUID.fromString(id)).update();

        charges.settle(id, PAID_AT);

        assertThat(statusOf(id)).isEqualTo("REFUNDED false");
    }
}

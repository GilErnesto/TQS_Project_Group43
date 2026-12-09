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
class JdbcChargeRepositoryIT {

    private static final Instant CREATED= Instant.parse("2026-12-09T09:40:00Z");
    private static final Instant DUE= Instant.parse("2026-12-09T10:10:00Z");
    private static final Instant PAID_AT= Instant.parse("2026-12-09T09:50:00Z");

    @Autowired
    private ChargeRepository charges;

    @Autowired
    private PaymentMethodRepository methods;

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

    @Test
    void openChargesAreReadBackAsStoredOldestFirst() {
        // Testa: listar as cobranças em aberto de uma conta.
        // Como: guarda uma cobrança de viagem pendente.
        // Espera: lista com essa cobrança, tipo TRIP, estado PENDING, valor, datas e a viagem.
        var id= tripCharge("4.50");

        assertThat(charges.open(account)).containsExactly(
                new Charge(id, ChargeKind.TRIP, tripId, null, new BigDecimal("4.50"), ChargeStatus.PENDING, CREATED, DUE));
    }

    @Test
    void anotherAccountSeesNoneOfIt() {
        // Testa: isolamento entre contas.
        // Como: outra conta consulta as cobranças em aberto e tenta bloquear a cobrança alheia.
        // Espera: lista vazia e Optional vazio.
        var id= tripCharge("4.50");
        var other= fixtures.user();

        assertThat(charges.open(other)).isEmpty();
        assertThat(charges.lockOpen(other, id)).isEmpty();
    }

    @Test
    void lockOpenFindsTheChargeOfTheAccount() {
        // Testa: bloquear uma cobrança em aberto para a pagar.
        // Como: guarda uma cobrança e pede-a pelo id, pela conta certa.
        // Espera: a cobrança vem completa.
        var id= tripCharge("4.50");

        assertThat(charges.lockOpen(account, id)).hasValueSatisfying(charge -> {
            assertThat(charge.id()).isEqualTo(id);
            assertThat(charge.amount()).isEqualByComparingTo("4.50");
        });
    }

    @Test
    void aPaidChargeIsNoLongerOpenAndUnblocksTheAccount() {
        // Testa: marcar como paga.
        // Como: guarda uma cobrança, marca-a paga e consulta de novo.
        // Espera: sem cobranças em aberto, hasOpenCharges falso, paid_at guardado e lockOpen vazio.
        var id= tripCharge("4.50");
        assertThat(charges.hasOpenCharges(account)).isTrue();

        charges.markPaid(id, PAID_AT);

        assertThat(charges.open(account)).isEmpty();
        assertThat(charges.hasOpenCharges(account)).isFalse();
        assertThat(charges.lockOpen(account, id)).isEmpty();
        var stored= jdbc.sql("SELECT status || ' ' || (paid_at IS NOT NULL) FROM charge WHERE id = ?")
                .params(UUID.fromString(id)).query(String.class).single();
        assertThat(stored).isEqualTo("PAID true");
    }

    @Test
    void unpaidChargesAreStillOpen() {
        // Testa: cobranças UNPAID (fora da janela de 30 min) continuam a pagar.
        // Como: marca a cobrança como UNPAID diretamente na base.
        // Espera: continua na lista com estado UNPAID.
        var id= tripCharge("4.50");
        jdbc.sql("UPDATE charge SET status = 'UNPAID' WHERE id = ?").params(UUID.fromString(id)).update();

        assertThat(charges.open(account)).extracting(Charge::status).containsExactly(ChargeStatus.UNPAID);
    }

    @Test
    void attemptsAreStoredWithTheOutcomeAndTheGatewayReference() {
        // Testa: registar tentativas de pagamento.
        // Como: guarda uma tentativa recusada (sem referência) e outra bem sucedida.
        // Espera: duas linhas em payment_attempt, REFUSED sem referência e SUCCEEDED com referência.
        var id= tripCharge("4.50");
        var method= new PaymentMethod(UUID.randomUUID().toString(), account, PaymentMethodType.CARD,
                "sim_pm_" + UUID.randomUUID(), "Visa •••• 4242", CREATED);
        methods.add(method);

        charges.addAttempt(id, method.id(), null, false, CREATED);
        charges.addAttempt(id, method.id(), "sim_ch_1", true, PAID_AT);

        var attempts= jdbc.sql("""
                        SELECT string_agg(status || ':' || coalesce(gateway_reference, '-'), ' ' ORDER BY created_at)
                        FROM payment_attempt WHERE charge_id = ?""")
                .params(UUID.fromString(id)).query(String.class).single();
        assertThat(attempts).isEqualTo("REFUSED:- SUCCEEDED:sim_ch_1");
    }
}

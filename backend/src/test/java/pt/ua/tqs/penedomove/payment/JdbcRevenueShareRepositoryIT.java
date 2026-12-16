package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/** The commission of US4.4 against the real schema. */
@SpringBootTest
@Transactional
class JdbcRevenueShareRepositoryIT {

    private static final Instant PAID_AT= Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant LATER= PAID_AT.plusSeconds(3600);

    @Autowired
    private RevenueShareRepository revenue;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String vehicle;
    private String account;

    private record Share(String client, BigDecimal gross, BigDecimal pct, BigDecimal commission, BigDecimal net,
            Instant recordedAt, Instant reversedAt) {
    }

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Revenue share " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        account= fixtures.user();
        commission("10");
    }

    private void commission(String pct) {
        jdbc.sql("UPDATE client SET commission_pct = CAST(? AS numeric) WHERE id = ?")
                .params(pct, UUID.fromString(client)).update();
    }

    private String charge(String kind, String amount, String status) {
        var id= UUID.randomUUID();
        var damage= "DAMAGE".equals(kind);
        var trip= fixtures.endedTrip(vehicle, hub, account, PAID_AT.minusSeconds(600), PAID_AT);
        jdbc.sql("""
                INSERT INTO charge (id, account_id, kind, trip_id, ticket_id, amount, status, created_at, due_at, paid_at)
                VALUES (:id, :account, :kind, :trip, :ticket, :amount, :status, :at, :at, :paid)""")
                .param("id", id)
                .param("account", UUID.fromString(account))
                .param("kind", kind)
                .param("trip", UUID.fromString(trip))
                .param("ticket", damage ? UUID.fromString(fixtures.ticket(vehicle)) : null, Types.OTHER)
                .param("amount", new BigDecimal(amount))
                .param("status", status)
                .param("at", PAID_AT.atOffset(ZoneOffset.UTC))
                .param("paid", "PAID".equals(status) ? PAID_AT.atOffset(ZoneOffset.UTC) : null,
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        return id.toString();
    }

    private Optional<Share> share(String chargeId) {
        return jdbc.sql("SELECT * FROM revenue_share WHERE charge_id = ?").param(UUID.fromString(chargeId))
                .query((rs, row) -> {
                    var reversed= rs.getObject("reversed_at", OffsetDateTime.class);
                    return new Share(rs.getString("client_id"), rs.getBigDecimal("gross"),
                            rs.getBigDecimal("commission_pct"), rs.getBigDecimal("commission_amount"),
                            rs.getBigDecimal("client_net"),
                            rs.getObject("recorded_at", OffsetDateTime.class).toInstant(),
                            reversed == null ? null : reversed.toInstant());
                })
                .optional();
    }

    @ParameterizedTest
    @CsvSource({
        "10, 4.50, 0.45, 4.05",
        "12.5, 4.50, 0.56, 3.94",
        "10, 0.05, 0.01, 0.04",
        "10, 0.04, 0.00, 0.04",
        "0, 4.50, 0.00, 4.50",
        "100, 4.50, 4.50, 0.00"
    })
    void theCommissionIsThePercentageOfTheClientRoundedToTheCent(String pct, BigDecimal amount, BigDecimal commission,
            BigDecimal net) {
        // Testa: AC1, comissão = X % do valor pago, arredondada ao cêntimo, e o resto é do cliente.
        // Como: viagem paga, com várias percentagens e valores, incluindo meio cêntimo, 0 % e 100 %.
        // Espera: comissão e líquido certos, que somam sempre o valor pago.
        commission(pct);
        var charge= charge("TRIP", amount.toPlainString(), "PAID");

        revenue.record(charge, PAID_AT);

        assertThat(share(charge)).contains(
                new Share(client, amount, new BigDecimal(pct).setScale(2), commission, net, PAID_AT, null));
    }

    @Test
    void aPaidNoShowFeeLeavesACommissionToo() {
        // Testa: as taxas de não comparência pagas também têm comissão.
        // Como: taxa de 4.00 € paga, com 10 %.
        // Espera: 0.40 de comissão e 3.60 líquidos.
        var booking= fixtures.noShowFee(account, vehicle, hub, PAID_AT, "4.00", "PAID");
        var charge= jdbc.sql("SELECT id::text FROM charge WHERE booking_id = ?").param(UUID.fromString(booking))
                .query(String.class).single();

        revenue.record(charge, PAID_AT);

        assertThat(share(charge)).hasValueSatisfying(share -> {
            assertThat(share.commission()).isEqualByComparingTo("0.40");
            assertThat(share.net()).isEqualByComparingTo("3.60");
        });
    }

    @ParameterizedTest
    @ValueSource(strings= {"PENDING", "UNPAID", "REFUNDED"})
    void aChargeThatIsNotPaidLeavesNoCommission(String status) {
        // Testa: AC2, cobranças falhadas ou por pagar não geram comissão.
        // Como: cobranças PENDING, UNPAID e REFUNDED.
        // Espera: nada gravado.
        var charge= charge("TRIP", "4.50", status);

        revenue.record(charge, PAID_AT);

        assertThat(share(charge)).isEmpty();
    }

    @Test
    void damageLeavesNoCommission() {
        // Testa: a comissão é só sobre viagens e taxas de não comparência.
        // Como: cobrança de danos paga.
        // Espera: nada gravado.
        var charge= charge("DAMAGE", "50.00", "PAID");

        revenue.record(charge, PAID_AT);

        assertThat(share(charge)).isEmpty();
    }

    @Test
    void aChargeIsRecordedOnceWithThePercentageItHadThen() {
        // Testa: mudar a percentagem depois não altera o que já foi gravado.
        // Como: grava com 10 %, muda para 50 % e grava outra vez.
        // Espera: continua a ser 10 % e a hora da primeira vez.
        var charge= charge("TRIP", "4.50", "PAID");
        revenue.record(charge, PAID_AT);

        commission("50");
        revenue.record(charge, LATER);

        assertThat(share(charge)).hasValueSatisfying(share -> {
            assertThat(share.commission()).isEqualByComparingTo("0.45");
            assertThat(share.recordedAt()).isEqualTo(PAID_AT);
        });
    }

    @Test
    void reversingKeepsTheAmountsAndTheFirstTime() {
        // Testa: AC3, a devolução reverte a comissão, uma só vez.
        // Como: reverte duas vezes, a horas diferentes.
        // Espera: os valores ficam e reversed_at é a primeira hora.
        var charge= charge("TRIP", "4.50", "PAID");
        revenue.record(charge, PAID_AT);

        revenue.reverse(charge, LATER);
        revenue.reverse(charge, LATER.plusSeconds(60));

        assertThat(share(charge)).hasValueSatisfying(share -> {
            assertThat(share.reversedAt()).isEqualTo(LATER);
            assertThat(share.commission()).isEqualByComparingTo("0.45");
        });
    }

    @Test
    void theMigrationRecordsTheChargesPaidBefore() throws IOException {
        // Testa: a V15 grava a comissão das cobranças já pagas, e só dessas.
        // Como: uma viagem paga, uma por pagar e uma já gravada com outra percentagem; corre o script da migração.
        // Espera: a paga fica gravada à hora do pagamento, a por pagar não, e a já gravada não muda.
        var paid= charge("TRIP", "4.50", "PAID");
        var unpaid= charge("TRIP", "4.50", "UNPAID");
        var recorded= charge("TRIP", "4.50", "PAID");
        commission("50");
        revenue.record(recorded, LATER);
        commission("10");

        jdbc.sql(new ClassPathResource("db/migration/V15__revenue_of_paid_charges.sql")
                .getContentAsString(StandardCharsets.UTF_8)).update();

        assertThat(share(paid)).contains(new Share(client, new BigDecimal("4.50"), new BigDecimal("10.00"),
                new BigDecimal("0.45"), new BigDecimal("4.05"), PAID_AT, null));
        assertThat(share(unpaid)).isEmpty();
        assertThat(share(recorded)).hasValueSatisfying(
                share -> assertThat(share.commission()).isEqualByComparingTo("2.25"));
    }
}

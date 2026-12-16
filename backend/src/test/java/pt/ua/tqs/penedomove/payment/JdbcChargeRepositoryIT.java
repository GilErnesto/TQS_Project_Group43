package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * The charge and payment attempt queries of US4.2 against the real schema, BR8's payment window included: a charge
 * created at 10:00 is due at 10:30, so at 10:29:59 it can still be paid and at 10:30:00 it is overdue.
 */
@SpringBootTest
@Transactional
class JdbcChargeRepositoryIT {

    private static final Instant CREATED= Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant DUE= CREATED.plus(Duration.ofMinutes(30));
    private static final Instant JUST_BEFORE_DUE= DUE.minusSeconds(1);

    @Autowired
    private ChargeRepository charges;

    @Autowired
    private PaymentAttemptRepository attempts;

    @Autowired
    private PaymentMethodRepository methods;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String account;
    private String vehicle;
    private String hub;
    private String method;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Charge Repository Org " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        account= fixtures.user();
        method= UUID.randomUUID().toString();
        methods.add(new PaymentMethod(method, account, PaymentMethodType.CARD, "sim_pm_" + UUID.randomUUID(),
                "Visa •••• 4242", CREATED));
    }

    private String tripCharge(String amount) {
        var trip= fixtures.endedTrip(vehicle, hub, account, CREATED.minusSeconds(600), CREATED);
        return charges.add(new NewCharge(account, ChargeKind.TRIP, trip, null, new BigDecimal(amount), CREATED, DUE));
    }

    private void attempt(String chargeId, PaymentAttemptStatus status) {
        attempts.add(new PaymentAttempt(UUID.randomUUID().toString(), chargeId, method, "sim_tx_" + UUID.randomUUID(),
                status, CREATED.plusSeconds(1)));
    }

    private String statusOf(String chargeId) {
        return jdbc.sql("SELECT status FROM charge WHERE id = ?").param(UUID.fromString(chargeId))
                .query(String.class).single();
    }

    private List<String> attemptStatusesOf(String chargeId) {
        return jdbc.sql("SELECT status FROM payment_attempt WHERE charge_id = ? ORDER BY status")
                .param(UUID.fromString(chargeId)).query(String.class).list();
    }

    @Test
    void lockReadsTheChargeAsStored() {
        var id= tripCharge("4.50");

        assertThat(charges.lock(id)).contains(
                new Charge(id, account, ChargeKind.TRIP, new BigDecimal("4.50"), ChargeStatus.PENDING, DUE));
    }

    @Test
    void lockOfAnUnknownChargeFindsNothing() {
        assertThat(charges.lock(UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    void markPaidStoresWhenItWasPaid() {
        var id= tripCharge("4.50");

        charges.markPaid(id, JUST_BEFORE_DUE);

        var row= jdbc.sql("SELECT status, paid_at FROM charge WHERE id = ?").param(UUID.fromString(id))
                .query((rs, n) -> rs.getString("status") + " " + rs.getObject("paid_at", OffsetDateTime.class)
                        .toInstant())
                .single();
        assertThat(row).isEqualTo("PAID " + JUST_BEFORE_DUE);
    }

    @Test
    void anAttemptIsStoredWithItsMethodAndTransactionReference() {
        var id= tripCharge("4.50");
        var attempt= new PaymentAttempt(UUID.randomUUID().toString(), id, method, "sim_tx_abc",
                PaymentAttemptStatus.REFUSED, CREATED.plusSeconds(1));

        attempts.add(attempt);

        var row= jdbc.sql("""
                        SELECT id::text, charge_id::text, payment_method_id::text, gateway_reference, status, created_at
                        FROM payment_attempt WHERE charge_id = ?""")
                .param(UUID.fromString(id))
                .query((rs, n) -> new PaymentAttempt(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), PaymentAttemptStatus.valueOf(rs.getString(5)),
                        rs.getObject(6, OffsetDateTime.class).toInstant()))
                .single();
        assertThat(row).isEqualTo(attempt);
    }

    @Test
    void anyAttemptStopsTheChargeFromBeingSentAgain() {
        var succeeded= tripCharge("4.50");
        attempt(succeeded, PaymentAttemptStatus.SUCCEEDED);
        var pending= tripCharge("4.50");
        attempt(pending, PaymentAttemptStatus.PENDING);
        var refused= tripCharge("4.50");
        attempt(refused, PaymentAttemptStatus.REFUSED);
        var expired= tripCharge("4.50");
        attempt(expired, PaymentAttemptStatus.EXPIRED);
        var none= tripCharge("4.50");

        assertThat(attempts.hasAny(succeeded)).isTrue();
        assertThat(attempts.hasAny(pending)).isTrue();
        assertThat(attempts.hasAny(refused)).isTrue();
        assertThat(attempts.hasAny(expired)).isTrue();
        assertThat(attempts.hasAny(none)).isFalse();
    }

    @Test
    void pendingWithoutAttemptFindsOnlyPendingChargesNeverSentWhoseWindowIsOpen() {
        var neverSent= tripCharge("4.50");
        var refused= tripCharge("4.50");
        attempt(refused, PaymentAttemptStatus.REFUSED);
        var paid= tripCharge("4.50");
        charges.markPaid(paid, CREATED.plusSeconds(1));

        assertThat(charges.pendingWithoutAttempt(JUST_BEFORE_DUE)).contains(neverSent).doesNotContain(refused, paid);
        assertThat(charges.pendingWithoutAttempt(DUE)).doesNotContain(neverSent);
    }

    @Test
    void lockOverdueFindsPendingChargesFromTheEndOfTheirWindow() {
        var pending= tripCharge("4.50");
        var paid= tripCharge("4.50");
        charges.markPaid(paid, CREATED.plusSeconds(1));

        assertThat(charges.lockOverdue(JUST_BEFORE_DUE)).doesNotContain(pending);
        assertThat(charges.lockOverdue(DUE)).contains(pending).doesNotContain(paid);
    }

    @Test
    void markUnpaidChangesOnlyPendingCharges() {
        var pending= tripCharge("4.50");
        var paid= tripCharge("4.50");
        charges.markPaid(paid, CREATED.plusSeconds(1));

        charges.markUnpaid(List.of(pending, paid));

        assertThat(statusOf(pending)).isEqualTo("UNPAID");
        assertThat(statusOf(paid)).isEqualTo("PAID");
        assertThat(charges.hasOpenCharges(account)).isTrue();
    }

    @Test
    void expirePendingChangesOnlyTheWaitingAttemptsOfTheGivenCharges() {
        var overdue= tripCharge("4.50");
        attempt(overdue, PaymentAttemptStatus.REFUSED);
        attempt(overdue, PaymentAttemptStatus.PENDING);
        var other= tripCharge("4.50");
        attempt(other, PaymentAttemptStatus.PENDING);

        assertThat(attempts.expirePending(List.of(overdue))).isEqualTo(1);

        assertThat(attemptStatusesOf(overdue)).containsExactly("EXPIRED", "REFUSED");
        assertThat(attemptStatusesOf(other)).containsExactly("PENDING");
    }

    @Test
    void emptyListsChangeNothing() {
        var pending= tripCharge("4.50");
        attempt(pending, PaymentAttemptStatus.PENDING);

        charges.markUnpaid(List.of());
        assertThat(attempts.expirePending(List.of())).isZero();

        assertThat(statusOf(pending)).isEqualTo("PENDING");
        assertThat(attemptStatusesOf(pending)).containsExactly("PENDING");
    }
}

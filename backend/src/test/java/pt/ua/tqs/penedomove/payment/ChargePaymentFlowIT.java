package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.booking.BookingService;
import pt.ua.tqs.penedomove.payment.RecordingPaymentGateway.SentCharge;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US4.2 end to end, through HTTP, the real database and the real Epic 8 events: the charge of an ended trip or of a
 * no-show is sent to the payment sandbox once its transaction has committed. Not transactional, so that the events
 * fire after a real commit; each test makes its own client, hubs, vehicle and user with random codes.
 *
 * <p>The recording gateway shows what was sent to the sandbox and can hold a charge; it gives this class a Spring
 * context of its own, closed after the class, as for {@link PaymentMethodConcurrencyIT}.
 */
@SpringBootTest
@AutoConfigureMockMvc(print= MockMvcPrint.NONE)
@Import(RecordingPaymentGatewayConfiguration.class)
@DirtiesContext
class ChargePaymentFlowIT {

    private static final String OWES= "You have a charge to pay. Pay it before booking or starting a trip.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RecordingPaymentGateway sandbox;

    @Autowired
    private ChargePaymentService payments;

    @Autowired
    private ChargeRepository charges;

    @Autowired
    private BookingService bookings;

    private Fixtures fixtures;
    private String client;
    private String start;
    private String destination;
    private String vehicle;
    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        sandbox.reset();
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Charge Payment Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
    }

    @AfterEach
    void tearDown() {
        sandbox.reset();
    }

    private ResultActions book(String vehicleCode) throws Exception {
        return mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(vehicleCode)));
    }

    private ResultActions startAt(String hub) throws Exception {
        return mvc.perform(post("/api/user/trips").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(hub)));
    }

    private ResultActions endAt(String hub) throws Exception {
        return mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(hub)));
    }

    /** Books, rides for 30 minutes (4.50 € at 0.15 €/min) and ends the trip at the destination. */
    private void rideFor30Minutes() throws Exception {
        book(vehicle).andExpect(status().isCreated());
        startAt(start).andExpect(status().isCreated());
        // 5 seconds less, so that the time the request takes does not start another billed minute
        jdbc.sql("""
                UPDATE trip SET started_at = now() - interval '30 minutes' + interval '5 seconds'
                WHERE account_id = ?""")
                .params(UUID.fromString(accountId)).update();
        endAt(destination).andExpect(status().isOk()).andExpect(jsonPath("$.finalAmount").value(4.50));
    }

    private String onlyCharge() {
        return jdbc.sql("SELECT id::text FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
    }

    private String chargeRow() {
        return jdbc.sql("""
                        SELECT kind || ' ' || status || ' ' || amount || ' ' || (paid_at IS NOT NULL)
                        FROM charge WHERE account_id = ?""")
                .params(UUID.fromString(accountId)).query(String.class).single();
    }

    private List<String> attemptsOf(String chargeId) {
        return jdbc.sql("""
                        SELECT a.status || ' ' || (a.payment_method_id = m.id) || ' ' || (a.gateway_reference LIKE 'sim_tx_%')
                        FROM payment_attempt a JOIN payment_method m ON m.account_id = ? AND m.removed_at IS NULL
                        WHERE a.charge_id = ? ORDER BY a.created_at""")
                .params(UUID.fromString(accountId), UUID.fromString(chargeId)).query(String.class).list();
    }

    private List<SentCharge> sentFor(String chargeId) {
        return sandbox.charges().stream().filter(sent -> sent.idempotencyKey().equals(chargeId)).toList();
    }

    /** Moves the end of the payment window, by the application's clock (the database's may differ slightly). */
    private void windowClosedSecondsAgo(String chargeId, int seconds) {
        jdbc.sql("UPDATE charge SET due_at = ? WHERE id = ?")
                .params(Timestamp.from(Instant.now().minusSeconds(seconds)), UUID.fromString(chargeId))
                .update();
    }

    /** A pending trip charge stored without its event, as if the application had stopped before sending it. */
    private String chargeWhoseEventWasMissed() {
        var trip= fixtures.endedTrip(vehicle, start, accountId, Instant.now().minusSeconds(600), Instant.now());
        var now= Instant.now();
        return charges.add(new NewCharge(accountId, ChargeKind.TRIP, trip, null, new BigDecimal("4.50"), now,
                now.plus(Duration.ofMinutes(30))));
    }

    @Test
    void endingATripChargesTheFinalAmountToTheCardAndTheUserCanBookAgain() throws Exception {
        // Testa: AC2 da US4.2 e BR8, de ponta a ponta com o evento TripEnded real.
        // Como: a utilizadora tem um cartão; viaja 30 minutos e termina num hub.
        // Espera: o sandbox recebe 4.50 € com o id da charge como chave; charge PAID com paid_at; uma tentativa
        // SUCCEEDED com o cartão e a referência da transação; a utilizadora volta a poder reservar.
        fixtures.paymentMethod(accountId);

        rideFor30Minutes();

        var chargeId= onlyCharge();
        assertThat(chargeRow()).isEqualTo("TRIP PAID 4.50 true");
        assertThat(attemptsOf(chargeId)).containsExactly("SUCCEEDED true true");
        assertThat(sentFor(chargeId)).singleElement().satisfies(sent -> {
            assertThat(sent.amount()).isEqualByComparingTo("4.50");
            assertThat(sent.reference()).startsWith("sim_pm_");
        });
        book(fixtures.vehicle(client, destination, "E_SCOOTER", "AVAILABLE")).andExpect(status().isCreated());
    }

    @Test
    void bookingTakesNoPayment() throws Exception {
        // Testa: AC1 da US4.2 (e BR8), reservar não cobra nada.
        // Como: a utilizadora com cartão reserva um veículo.
        // Espera: reserva criada; nada enviado ao sandbox; nenhuma charge.
        fixtures.paymentMethod(accountId);

        book(vehicle).andExpect(status().isCreated());

        assertThat(sandbox.charges()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
    }

    @Test
    void anExpiredBookingChargesTheNoShowFeeToTheCard() throws Exception {
        // Testa: AC4 da US4.2 (BR4), com o evento NoShowCharged real.
        // Como: a reserva acabou há 1 minuto sem viagem; corre a verificação das reservas.
        // Espera: charge NO_SHOW de 4.00 € PAID e uma tentativa SUCCEEDED.
        fixtures.paymentMethod(accountId);
        book(vehicle).andExpect(status().isCreated());
        jdbc.sql("""
                UPDATE booking SET start_at = now() - interval '21 minutes', hold_until = now() - interval '1 minute'
                WHERE account_id = ?""")
                .params(UUID.fromString(accountId)).update();

        assertThat(bookings.expireEndedHolds()).isPositive();

        assertThat(chargeRow()).isEqualTo("NO_SHOW PAID 4.00 true");
        assertThat(attemptsOf(onlyCharge())).containsExactly("SUCCEEDED true true");
    }

    @Test
    void aRefusedCardLeavesTheTripUnpaidAndTheUserBlockedUntilAndAfterTheWindowCloses() throws Exception {
        // Testa: AC2 da US4.2 com recusa, e BR8.
        // Como: o cartão regista mas o sandbox recusa as cobranças; a viagem termina; depois a janela de 30 min fecha.
        // Espera: charge PENDING com uma tentativa REFUSED e utilizadora bloqueada; o job não volta a enviar a charge
        // (o retry é da US4.3); fechada a janela, charge UNPAID e utilizadora ainda bloqueada.
        fixtures.decliningPaymentMethod(accountId);
        rideFor30Minutes();
        var chargeId= onlyCharge();
        var another= fixtures.vehicle(client, destination, "E_SCOOTER", "AVAILABLE");

        assertThat(chargeRow()).isEqualTo("TRIP PENDING 4.50 false");
        assertThat(attemptsOf(chargeId)).containsExactly("REFUSED true true");
        book(another).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(OWES));

        payments.collectPending();
        assertThat(sentFor(chargeId)).hasSize(1);

        windowClosedSecondsAgo(chargeId, 0);
        payments.expireOverdue();

        assertThat(chargeRow()).isEqualTo("TRIP UNPAID 4.50 false");
        assertThat(attemptsOf(chargeId)).containsExactly("REFUSED true true");
        book(another).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(OWES));
    }

    @Test
    void anMbWayChargeNeverApprovedExpiresWhenTheWindowCloses() throws Exception {
        // Testa: MB WAY pendente (BR8: o utilizador tem a janela para aprovar).
        // Como: o número MB WAY regista mas nunca aprova; a viagem termina; depois a janela fecha.
        // Espera: charge PENDING com tentativa PENDING; fechada a janela, charge UNPAID e tentativa EXPIRED.
        jdbc.sql("""
                INSERT INTO payment_method (id, account_id, type, gateway_reference, label)
                VALUES (?, ?, 'MB_WAY', ?, 'MB WAY •••• 001')""")
                .params(UUID.randomUUID(), UUID.fromString(accountId), "sim_pm_pending_" + UUID.randomUUID())
                .update();
        rideFor30Minutes();
        var chargeId= onlyCharge();

        assertThat(chargeRow()).isEqualTo("TRIP PENDING 4.50 false");
        assertThat(attemptsOf(chargeId)).containsExactly("PENDING true true");

        windowClosedSecondsAgo(chargeId, 1);
        payments.expireOverdue();

        assertThat(chargeRow()).isEqualTo("TRIP UNPAID 4.50 false");
        assertThat(attemptsOf(chargeId)).containsExactly("EXPIRED true true");
    }

    @Test
    void withoutAPaymentMethodTheChargeWaitsAndTheJobSendsItOnceOneIsAdded() throws Exception {
        // Testa: sem método ativo no momento da cobrança não há tentativa; a rede de segurança cobra depois.
        // Como: a viagem termina; o método é removido antes de a charge ser enviada; depois a utilizadora regista outro
        // e corre o job.
        // Espera: sem método, charge PENDING sem tentativas; com o novo cartão, o job deixa-a PAID.
        fixtures.paymentMethod(accountId);
        book(vehicle).andExpect(status().isCreated());
        startAt(start).andExpect(status().isCreated());
        jdbc.sql("UPDATE payment_method SET removed_at = now() WHERE account_id = ?")
                .params(UUID.fromString(accountId)).update();
        endAt(destination).andExpect(status().isOk());
        var chargeId= onlyCharge();

        assertThat(chargeRow()).startsWith("TRIP PENDING");
        assertThat(attemptsOf(chargeId)).isEmpty();
        assertThat(sentFor(chargeId)).isEmpty();

        fixtures.paymentMethod(accountId);
        payments.collectPending();

        assertThat(chargeRow()).startsWith("TRIP PAID");
        assertThat(attemptsOf(chargeId)).containsExactly("SUCCEEDED true true");
    }

    @Test
    void theJobChargesAPendingChargeWhoseEventWasMissed() {
        // Testa: a rede de segurança contra eventos perdidos.
        // Como: uma charge PENDING gravada sem evento (como num reinício); corre o job.
        // Espera: a charge fica PAID com uma tentativa SUCCEEDED.
        fixtures.paymentMethod(accountId);
        var chargeId= chargeWhoseEventWasMissed();

        payments.collectPending();

        assertThat(chargeRow()).isEqualTo("TRIP PAID 4.50 true");
        assertThat(attemptsOf(chargeId)).containsExactly("SUCCEEDED true true");
    }

    @Test
    void theEventAndTheJobAtTheSameTimeChargeOnlyOnce() throws Exception {
        // Testa: idempotência com concorrência real (o lock FOR UPDATE da charge).
        // Como: o caminho do evento (collect) envia a charge e o sandbox retém-no, já com resposta, dentro da
        // transação; o job arranca entretanto. Só se liberta o primeiro quando o job está à espera do lock da charge
        // ou já terminou, sem sleeps.
        // Espera: o sandbox recebe a charge uma só vez; uma tentativa SUCCEEDED; charge PAID.
        fixtures.paymentMethod(accountId);
        var chargeId= chargeWhoseEventWasMissed();
        var held= sandbox.holdFirstCharge();

        try (var threads= Executors.newFixedThreadPool(2)) {
            Future<ChargePaymentService.Outcome> event= threads.submit(() -> payments.collect(chargeId));
            assertThat(held.awaitReached()).as("the event's charge reached the sandbox").isTrue();
            Future<Integer> job= threads.submit(() -> payments.collectPending());
            waitUntilBlockedOnALockOrDone(job);
            held.release();

            assertThat(event.get(30, TimeUnit.SECONDS)).isEqualTo(ChargePaymentService.Outcome.PAID);
            job.get(30, TimeUnit.SECONDS);
        }

        assertThat(sentFor(chargeId)).hasSize(1);
        assertThat(attemptsOf(chargeId)).containsExactly("SUCCEEDED true true");
        assertThat(chargeRow()).isEqualTo("TRIP PAID 4.50 true");
    }

    private void waitUntilBlockedOnALockOrDone(Future<?> job) throws Exception {
        var deadline= System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            if (waitingOnALock()) {
                return;
            }
            try {
                job.get(20, TimeUnit.MILLISECONDS);
                return;
            } catch (TimeoutException stillRunning) {
                // check the locks again
            }
        }
        throw new AssertionError("The job neither waited on a lock nor finished.");
    }

    private boolean waitingOnALock() {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                       WHERE datname = current_database() AND wait_event_type = 'Lock'
                                         AND query LIKE '%FROM charge%FOR UPDATE%')""")
                .query(Boolean.class).single();
    }
}

package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US8.1 end to end, through HTTP and the real database. Not transactional: each test makes its own client, hub,
 * vehicle and user with random codes, so the data left behind does not affect other tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class BookingFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private BookingService bookings;

    @Autowired
    private TelemetryHandler telemetry;

    @Autowired
    private ApplicationEvents events;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String vehicle;
    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Booking Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_BIKE:TOURIST", "E_BIKE:RESIDENT");
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
        fixtures.paymentMethod(accountId);
    }

    private ResultActions book(String userEmail, String vehicleCode) throws Exception {
        return mvc.perform(post("/api/user/bookings").with(csrf()).with(user(userEmail).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(vehicleCode)));
    }

    private String state(String code) {
        return jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(code).query(String.class).single();
    }

    private String bookingStatus() {
        return jdbc.sql("SELECT b.status FROM booking b WHERE b.account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
    }

    private String bookingId() {
        return jdbc.sql("SELECT id::text FROM booking WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
    }

    private void holdEndedMinutesAgo(int minutes) {
        holdEndedMinutesAgo(accountId, minutes);
    }

    private void holdEndedMinutesAgo(String account, int minutes) {
        jdbc.sql("""
                UPDATE booking SET start_at = now() - make_interval(mins => ? + 20), hold_until = now() - make_interval(mins => ?)
                WHERE account_id = ?""")
                .params(minutes, minutes, UUID.fromString(account))
                .update();
    }

    private List<String> bookingsOf(String account) {
        return jdbc.sql("""
                        SELECT v.code || ' ' || b.status FROM booking b JOIN vehicle v ON v.id = b.vehicle_id
                        WHERE b.account_id = ?""")
                .params(UUID.fromString(account)).query(String.class).list();
    }

    private int chargesOf(String account) {
        return jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(account)).query(Integer.class).single();
    }

    @Test
    void bookingReservesTheVehicleAndRecordsWhy() throws Exception {
        // Testa: AC3 da US8.1, reservar muda o estado do veículo.
        // Como: a utilizadora reserva um veículo disponível do seu hub.
        // Espera: 201 com a reserva ACTIVE de 20 min; o veículo fica RESERVED e o histórico guarda a causa BOOKING.
        book(email, vehicle)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleCode").value(vehicle))
                .andExpect(jsonPath("$.hubCode").value(hub))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(state(vehicle)).isEqualTo("RESERVED");
        var cause= jdbc.sql("""
                        SELECT c.cause FROM vehicle_state_change c JOIN vehicle v ON v.id = c.vehicle_id
                        WHERE v.code = ? AND c.to_state = 'RESERVED'""")
                .params(vehicle).query(String.class).single();
        assertThat(cause).isEqualTo("BOOKING");
        var heldFor= jdbc.sql("SELECT EXTRACT(EPOCH FROM hold_until - start_at) FROM booking WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(BigDecimal.class).single();
        assertThat(heldFor).isEqualByComparingTo("1200");
        mvc.perform(get("/api/user/bookings/current").with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleCode").value(vehicle));
    }

    @Test
    void aReservedVehicleIsNoLongerOfferedOrBookable() throws Exception {
        // Testa: AC3 e AC5, depois de reservado o veículo deixa de aparecer e outra pessoa não o reserva.
        // Como: a utilizadora reserva; outro utilizador com meio de pagamento tenta o mesmo veículo.
        // Espera: o veículo sai da pesquisa e o segundo pedido recebe 409 com mensagem clara.
        book(email, vehicle).andExpect(status().isCreated());
        var other= fixtures.user();
        fixtures.paymentMethod(other);

        book(Fixtures.emailOf(other), vehicle)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is not available. Someone else may have just booked it."));
        mvc.perform(get("/api/user/vehicles/search").param("hubCode", hub).with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].vehicles[*].code").isEmpty());
    }

    @Test
    void withoutAPaymentMethodNothingIsBooked() throws Exception {
        // Testa: AC2, a reserva só é confirmada com um meio de pagamento válido.
        // Como: um utilizador sem meio de pagamento tenta reservar.
        // Espera: 409 e o veículo continua disponível.
        var other= fixtures.user();

        book(Fixtures.emailOf(other), vehicle)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Add a payment method before booking a vehicle."));
        assertThat(state(vehicle)).isEqualTo("AVAILABLE");
    }

    @Test
    void aBookingNotUsedIn20MinutesExpiresAndChargesTheNoShowFee() throws Exception {
        // Testa: AC6 da US8.1 (BR4), a reserva expira sem viagem.
        // Como: a reserva terminou há 1 minuto; corre a verificação das reservas.
        // Espera: reserva EXPIRED, veículo AVAILABLE, charge NO_SHOW de 4.00 € (taxa por omissão), paga no sandbox
        // (US4.2), evento NoShowCharged com essa charge e notificação.
        book(email, vehicle).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);

        assertThat(bookings.expireEndedHolds()).isPositive();

        assertThat(bookingStatus()).isEqualTo("EXPIRED");
        assertThat(state(vehicle)).isEqualTo("AVAILABLE");
        var charge= jdbc.sql("SELECT kind || ' ' || status || ' ' || amount FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(charge).isEqualTo("NO_SHOW PAID 4.00");
        var chargeId= jdbc.sql("SELECT id::text FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(events.stream(NoShowCharged.class))
                .containsExactly(new NoShowCharged(bookingId(), accountId, chargeId, new BigDecimal("4.00")));
        var notification= jdbc.sql("SELECT type FROM notification WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(notification).isEqualTo(BookingService.NO_SHOW);
    }

    @Test
    void aUserWhoOwesTheNoShowFeeCannotBookUntilItIsPaid() throws Exception {
        // Testa: BR8, quem deve dinheiro não reserva.
        // Como: o sandbox recusa o cartão (US4.2); a reserva expirou e a taxa ficou por pagar; a utilizadora tenta
        // outro veículo.
        // Espera: 409 a pedir o pagamento.
        fixtures.decliningPaymentMethod(accountId);
        book(email, vehicle).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);
        bookings.expireEndedHolds();
        var another= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");

        book(email, another)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have a charge to pay. Pay it before booking or starting a trip."));
    }

    @Test
    void aHoldThatHasNotEndedIsKept() throws Exception {
        // Testa: a verificação não mexe em reservas ainda dentro dos 20 minutos.
        // Como: reserva acabada de fazer; corre a verificação.
        // Espera: a reserva continua ACTIVE e o veículo RESERVED.
        book(email, vehicle).andExpect(status().isCreated());

        bookings.expireEndedHolds();

        assertThat(bookingStatus()).isEqualTo("ACTIVE");
        assertThat(state(vehicle)).isEqualTo("RESERVED");
    }

    @Test
    void anEndedHoldFreesTheVehicleForAnotherUserBeforeTheScheduledCheck() throws Exception {
        // Testa: BR4, a reserva expirada não bloqueia outro utilizador até à próxima verificação.
        // Como: a utilizadora reserva e a reserva termina há 1 minuto; outra utilizadora reserva o mesmo veículo sem correr a verificação.
        // Espera: 201 para a outra utilizadora; a reserva da primeira fica EXPIRED com taxa NO_SHOW.
        book(email, vehicle).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);
        var other= fixtures.user();
        fixtures.paymentMethod(other);

        book(Fixtures.emailOf(other), vehicle).andExpect(status().isCreated());

        assertThat(bookingStatus()).isEqualTo("EXPIRED");
        assertThat(jdbc.sql("SELECT kind FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single()).isEqualTo("NO_SHOW");
    }

    @Test
    void bookingAVehicleLeavesTheEndedHoldsOfOtherVehiclesToTheScheduledCheck() throws Exception {
        // Testa: reservar um veículo não expira as reservas acabadas de outros utilizadores noutros veículos.
        // Como: terminaram há 1 minuto a reserva da utilizadora e a de um segundo utilizador, noutro veículo; uma
        // terceira pessoa reserva o veículo da utilizadora.
        // Espera: 201 e a da utilizadora EXPIRED; a do segundo continua ACTIVE, sem charge e com o veículo RESERVED,
        // até correr a verificação.
        var untouched= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        var second= fixtures.user();
        fixtures.paymentMethod(second);
        book(email, vehicle).andExpect(status().isCreated());
        book(Fixtures.emailOf(second), untouched).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);
        holdEndedMinutesAgo(second, 1);
        var third= fixtures.user();
        fixtures.paymentMethod(third);

        book(Fixtures.emailOf(third), vehicle).andExpect(status().isCreated());

        assertThat(bookingStatus()).isEqualTo("EXPIRED");
        assertThat(bookingsOf(second)).containsExactly(untouched + " ACTIVE");
        assertThat(chargesOf(second)).isZero();
        assertThat(state(untouched)).isEqualTo("RESERVED");
        bookings.expireEndedHolds();
        assertThat(bookingsOf(second)).containsExactly(untouched + " EXPIRED");
        assertThat(chargesOf(second)).isEqualTo(1);
    }

    @Test
    void theUsersOwnEndedHoldOnAnotherVehicleAsksForTheFeeBeforeTheScheduledCheck() throws Exception {
        // Testa: BR8, com a própria reserva acabada, a mensagem é a da cobrança e não a de já ter uma reserva ativa.
        // Como: a reserva da utilizadora terminou há 1 minuto; ela reserva outro veículo sem correr a verificação.
        // Espera: 409 a pedir o pagamento. O pedido recusado não grava nada: a taxa fica para a verificação.
        var another= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        book(email, vehicle).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);

        book(email, another)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have a charge to pay. Pay it before booking or starting a trip."));

        assertThat(state(another)).isEqualTo("AVAILABLE");
        assertThat(chargesOf(accountId)).isZero();
        bookings.expireEndedHolds();
        assertThat(bookingStatus()).isEqualTo("EXPIRED");
        assertThat(chargesOf(accountId)).isEqualTo(1);
    }

    @Test
    void withoutANoShowFeeTheUsersOwnEndedHoldDoesNotDelayTheNextBooking() throws Exception {
        // Testa: com taxa de não comparência 0, a própria reserva acabada não impede uma nova.
        // Como: cliente com taxa 0; a reserva da utilizadora terminou há 1 minuto; ela reserva outro veículo sem
        // correr a verificação.
        // Espera: 201; a reserva antiga fica EXPIRED, o veículo dela AVAILABLE e não há charge.
        jdbc.sql("UPDATE rule_set SET no_show_fee = 0 WHERE client_id = ?").params(UUID.fromString(client)).update();
        var another= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        book(email, vehicle).andExpect(status().isCreated());
        holdEndedMinutesAgo(1);

        book(email, another).andExpect(status().isCreated());

        assertThat(bookingsOf(accountId)).containsExactlyInAnyOrder(vehicle + " EXPIRED", another + " ACTIVE");
        assertThat(state(vehicle)).isEqualTo("AVAILABLE");
        assertThat(chargesOf(accountId)).isZero();
    }

    @Test
    void aBookingForLaterKeepsTheVehicleUntil20MinutesAfterItsStart() throws Exception {
        // Testa: AC1 da US8.3 (BR6), reserva antecipada pela API e base de dados reais.
        // Como: a utilizadora reserva para daqui a 3 horas.
        // Espera: 201; reserva com início e fim guardados; o veículo fica RESERVED já; a verificação não a expira.
        var start= Instant.now().plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS);

        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"startAt\":\"%s\"}".formatted(vehicle, start)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startAt").value(start.toString()));

        assertThat(state(vehicle)).isEqualTo("RESERVED");
        var stored= jdbc.sql("SELECT EXTRACT(EPOCH FROM start_at)::bigint || ' ' || EXTRACT(EPOCH FROM hold_until - start_at) FROM booking WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(stored).isEqualTo(start.getEpochSecond() + " 1200.000000");
        bookings.expireEndedHolds();
        assertThat(bookingStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void cancellingInTimeIsFreeAndOffersTheVehicleAgain() throws Exception {
        // Testa: AC3 da US8.3 (BR5), cancelamento grátis.
        // Como: reserva para daqui a 1 hora; a utilizadora cancela.
        // Espera: 200 com taxa 0; reserva CANCELLED; veículo AVAILABLE; nenhuma charge; pode reservar de novo.
        var start= Instant.now().plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.SECONDS);
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"startAt\":\"%s\"}".formatted(vehicle, start)))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/user/bookings/current").with(csrf()).with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fee").value(0));

        assertThat(bookingStatus()).isEqualTo("CANCELLED");
        assertThat(state(vehicle)).isEqualTo("AVAILABLE");
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
        book(email, vehicle).andExpect(status().isCreated());
    }

    @Test
    void cancellingAnImmediateBookingChargesTheNoShowFee() throws Exception {
        // Testa: BR5 numa reserva para agora.
        // Como: a utilizadora reserva para agora e cancela logo.
        // Espera: 200 com taxa 4.00; charge NO_SHOW, paga no sandbox (US4.2), e evento NoShowCharged.
        book(email, vehicle).andExpect(status().isCreated());

        mvc.perform(delete("/api/user/bookings/current").with(csrf()).with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fee").value(4.00));

        assertThat(jdbc.sql("SELECT kind || ' ' || status || ' ' || amount FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single()).isEqualTo("NO_SHOW PAID 4.00");
        assertThat(events.stream(NoShowCharged.class)).hasSize(1);
    }

    @Test
    void aMaintenanceTicketCancelsTheBookingWithoutAFee() throws Exception {
        // Testa: ReservationAtRisk vindo de um ticket (US10.1), tratado pela reserva.
        // Como: a utilizadora reserva; um técnico abre um ticket para o veículo.
        // Espera: reserva CANCELLED, veículo em MAINTENANCE, notificação de cancelamento e nenhuma charge.
        book(email, vehicle).andExpect(status().isCreated());
        var technician= fixtures.technician();

        mvc.perform(post("/api/technician/tickets").with(csrf()).with(user(technician).roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"faultCode\":\"BRAKE\",\"severity\":\"BLOCKING\"}".formatted(vehicle)))
                .andExpect(status().isCreated());

        assertThat(bookingStatus()).isEqualTo("CANCELLED");
        assertThat(state(vehicle)).isEqualTo("MAINTENANCE");
        assertThat(jdbc.sql("SELECT type FROM notification WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(String.class).single()).isEqualTo(BookingService.CANCELLED);
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
    }

    @Test
    void aFaultReportedByTelemetryCancelsTheBooking() throws Exception {
        // Testa: ReservationAtRisk vindo da telemetria (US6.1).
        // Como: a utilizadora reserva; o veículo reporta uma avaria.
        // Espera: reserva CANCELLED e a utilizadora pode reservar outro veículo.
        book(email, vehicle).andExpect(status().isCreated());

        telemetry.handle(new TelemetryReading(vehicle, Instant.now(), 90, 40.64, -8.65, hub, true, "MOTOR"));

        assertThat(bookingStatus()).isEqualTo("CANCELLED");
        var another= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        book(email, another).andExpect(status().isCreated());
    }
}

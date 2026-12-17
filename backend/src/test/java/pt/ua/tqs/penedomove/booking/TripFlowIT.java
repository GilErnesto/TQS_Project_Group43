package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US8.2 end to end, through HTTP and the real database: book, start at the vehicle's hub, end at another hub. Not
 * transactional: each test makes its own client, hubs, vehicle and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TripFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TripService trips;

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
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Trip Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 2);
        vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
        fixtures.paymentMethod(accountId);
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(vehicle)))
                .andExpect(status().isCreated());
    }

    private ResultActions startAt(String hub) throws Exception {
        return mvc.perform(post("/api/user/trips").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(hub)));
    }

    private ResultActions endAt(String hub) throws Exception {
        return mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(email).roles("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(hub)));
    }

    private String vehicleRow() {
        return jdbc.sql("""
                        SELECT v.state || ' ' || coalesce(h.code, '-') FROM vehicle v LEFT JOIN hub h ON h.id = v.hub_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    private void tripStartedMinutesAgo(int minutes) {
        // 5 seconds less, so that the time the request takes does not start another billed minute
        jdbc.sql("""
                UPDATE trip SET started_at = now() - make_interval(mins => ?) + interval '5 seconds'
                WHERE account_id = ?""")
                .params(minutes, UUID.fromString(accountId)).update();
    }

    @Test
    void aBookingForLaterCannotStartATripBeforeItsStart() throws Exception {
        // Testa: BR6, a viagem de uma reserva para mais tarde não começa antes da hora marcada.
        // Como: outra utilizadora reserva um veículo para daqui a 2 horas e inicia a viagem já.
        // Espera: 409 com "Your booking has not started yet."; o veículo fica RESERVED.
        var laterVehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        var laterUser= fixtures.user();
        fixtures.paymentMethod(laterUser);
        var laterEmail= Fixtures.emailOf(laterUser);
        var startAt= Instant.now().plus(Duration.ofHours(2)).truncatedTo(ChronoUnit.SECONDS);
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(laterEmail).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"startAt\":\"%s\"}".formatted(laterVehicle, startAt)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/user/trips").with(csrf()).with(user(laterEmail).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(start)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Your booking has not started yet."));

        assertThat(jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(laterVehicle).query(String.class).single())
                .isEqualTo("RESERVED");
    }

    @Test
    void aTripFromOneHubToAnotherIsChargedForTheTimeUsed() throws Exception {
        // Testa: AC1, AC2, AC4 e AC7 da US8.2, de ponta a ponta.
        // Como: a utilizadora inicia no hub do veículo; a viagem dura 30 min; termina no hub de destino.
        // Espera: em uso e fora do hub durante a viagem; no fim AVAILABLE no destino, 30 min a 0.15 € = 4.50 € numa charge TRIP, paga no sandbox (US4.2).
        startAt(start)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startHubCode").value(start));
        assertThat(vehicleRow()).isEqualTo("IN_USE -");
        tripStartedMinutesAgo(30);

        endAt(destination)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENDED"))
                .andExpect(jsonPath("$.endHubCode").value(destination))
                .andExpect(jsonPath("$.billedMinutes").value(30))
                .andExpect(jsonPath("$.overtimeMinutes").value(0))
                .andExpect(jsonPath("$.finalAmount").value(4.50));

        assertThat(vehicleRow()).isEqualTo("AVAILABLE " + destination);
        var stored= jdbc.sql("""
                        SELECT t.status || ' ' || t.billed_minutes || ' ' || t.final_amount || ' ' || b.status
                        FROM trip t JOIN booking b ON b.id = t.booking_id WHERE t.account_id = ?""")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(stored).isEqualTo("ENDED 30 4.50 STARTED");
        var charge= jdbc.sql("""
                        SELECT kind || ' ' || status || ' ' || amount || ' ' || EXTRACT(EPOCH FROM due_at - created_at)
                        FROM charge WHERE account_id = ?""")
                .params(UUID.fromString(accountId)).query(String.class).single();
        assertThat(charge).isEqualTo("TRIP PAID 4.50 1800.000000");
    }

    @Test
    void startingATripLeavesTheEndedHoldsOfOtherVehiclesToTheScheduledCheck() throws Exception {
        // Testa: o uso imediato só expira a reserva acabada do veículo pedido.
        // Como: terminaram há 1 minuto a reserva da utilizadora e a de um segundo utilizador, noutro veículo; uma
        // terceira pessoa, sem reserva, usa já o veículo do segundo.
        // Espera: 201 e a reserva do segundo EXPIRED; a da utilizadora continua ACTIVE, sem charge, até à verificação.
        var wanted= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        var second= fixtures.user();
        fixtures.paymentMethod(second);
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(Fixtures.emailOf(second)).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(wanted)))
                .andExpect(status().isCreated());
        jdbc.sql("""
                UPDATE booking SET start_at = now() - interval '21 minutes', hold_until = now() - interval '1 minute'
                WHERE account_id IN (?, ?)""")
                .params(UUID.fromString(accountId), UUID.fromString(second)).update();
        var third= fixtures.user();
        fixtures.paymentMethod(third);

        mvc.perform(post("/api/user/trips").with(csrf()).with(user(Fixtures.emailOf(third)).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"vehicleCode\":\"%s\"}".formatted(start, wanted)))
                .andExpect(status().isCreated());

        assertThat(bookingStatusOf(second)).isEqualTo("EXPIRED");
        assertThat(bookingStatusOf(accountId)).isEqualTo("ACTIVE");
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
        assertThat(vehicleRow()).isEqualTo("RESERVED " + start);
        bookings.expireEndedHolds();
        assertThat(bookingStatusOf(accountId)).isEqualTo("EXPIRED");
    }

    private String bookingStatusOf(String account) {
        return jdbc.sql("SELECT status FROM booking WHERE account_id = ?")
                .params(UUID.fromString(account)).query(String.class).single();
    }

    @Test
    void anAvailableVehicleCanBeUsedWithoutABooking() throws Exception {
        // Testa: AC2 da US8.3, uso imediato de ponta a ponta.
        // Como: outro veículo disponível no hub de partida; um segundo utilizador, com meio de pagamento e sem
        // reserva, usa-o já e termina no hub de destino.
        // Espera: 201, viagem sem reserva, veículo IN_USE fora do hub; ao terminar paga como uma viagem normal.
        var other= fixtures.user();
        fixtures.paymentMethod(other);
        var otherEmail= Fixtures.emailOf(other);
        var free= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");

        mvc.perform(post("/api/user/trips").with(csrf()).with(user(otherEmail).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"vehicleCode\":\"%s\"}".formatted(start, free)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleCode").value(free));

        var row= jdbc.sql("""
                        SELECT coalesce(t.booking_id::text, '-') || ' ' || v.state || ' ' || coalesce(v.hub_id::text, '-')
                        FROM trip t JOIN vehicle v ON v.id = t.vehicle_id WHERE t.account_id = ?""")
                .params(UUID.fromString(other)).query(String.class).single();
        assertThat(row).isEqualTo("- IN_USE -");
        mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(otherEmail).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"%s\"}".formatted(destination)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billedMinutes").value(1));
    }

    @Test
    void overtimeBeyondTheGracePeriodIsChargedAtTheOvertimeRate() throws Exception {
        // Testa: AC5, BR2 com os valores do rule set (máximo 120 min, tolerância 10, 0.40 €/min extra).
        // Como: a viagem dura 135 minutos.
        // Espera: 5 min extra; 130 x 0.15 + 5 x 0.40 = 21.50 €.
        startAt(start).andExpect(status().isCreated());
        tripStartedMinutesAgo(135);

        endAt(destination)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeMinutes").value(5))
                .andExpect(jsonPath("$.normalAmount").value(19.50))
                .andExpect(jsonPath("$.overtimeAmount").value(2.00))
                .andExpect(jsonPath("$.finalAmount").value(21.50));
    }

    @Test
    void aTripDoesNotStartAtAnotherHub() throws Exception {
        // Testa: AC1, a viagem começa no hub onde está o veículo.
        // Como: a utilizadora tenta iniciar no hub de destino.
        // Espera: 409 e o veículo continua reservado no hub de partida.
        startAt(destination)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is not at this hub. It is at %s.".formatted(start)));
        assertThat(vehicleRow()).isEqualTo("RESERVED " + start);
    }

    @Test
    void aTripDoesNotEndAtAFullHub() throws Exception {
        // Testa: AC3, só termina num hub com espaço livre.
        // Como: o hub de destino tem 2 lugares, ambos ocupados.
        // Espera: 409; a viagem continua e nada é cobrado.
        fixtures.vehicle(client, destination, "E_SCOOTER", "AVAILABLE");
        fixtures.vehicle(client, destination, "E_SCOOTER", "UNAVAILABLE");
        startAt(start).andExpect(status().isCreated());

        endAt(destination)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub has no free space. End the trip at another hub."));
        assertThat(vehicleRow()).isEqualTo("IN_USE -");
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
    }

    @Test
    void aHubWithOneFreeSpaceTakesTheVehicle() throws Exception {
        // Testa: o veículo em viagem não conta para a lotação de nenhum hub.
        // Como: o hub de destino tem 2 lugares e 1 ocupado; a utilizadora termina lá.
        // Espera: a viagem termina e o veículo fica estacionado no destino.
        fixtures.vehicle(client, destination, "E_SCOOTER", "AVAILABLE");
        startAt(start).andExpect(status().isCreated());

        endAt(destination).andExpect(status().isOk());
        assertThat(vehicleRow()).isEqualTo("AVAILABLE " + destination);
    }

    @Test
    void untilTheTripIsPaidTheUserCannotBookAgain() throws Exception {
        // Testa: AC8 (BR8), com a charge por pagar não há nova reserva.
        // Como: o sandbox recusa o cartão (US4.2); a viagem terminou e ficou por pagar; a utilizadora tenta reservar
        // outro veículo.
        // Espera: 409 a pedir o pagamento.
        fixtures.decliningPaymentMethod(accountId);
        startAt(start).andExpect(status().isCreated());
        endAt(destination).andExpect(status().isOk());
        var another= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");

        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"%s\"}".formatted(another)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You have a charge to pay. Pay it before booking or starting a trip."));
    }

    @Test
    void theUserIsRemindedOnce10MinutesBeforeTheMaximum() throws Exception {
        // Testa: AC6, aviso antes da duração máxima (120 min).
        // Como: a viagem começou há 112 min; a verificação corre duas vezes.
        // Espera: uma única notificação TRIP_ENDING.
        startAt(start).andExpect(status().isCreated());
        tripStartedMinutesAgo(112);

        trips.remindTripsNearTheirMaximum();
        trips.remindTripsNearTheirMaximum();

        var reminders= jdbc.sql("SELECT count(*) FROM notification WHERE account_id = ? AND type = 'TRIP_ENDING'")
                .params(UUID.fromString(accountId)).query(Integer.class).single();
        assertThat(reminders).isEqualTo(1);
    }

    @Test
    void aTripFarFromItsMaximumIsNotReminded() throws Exception {
        // Testa: AC6, sem aviso antes do tempo.
        // Como: a viagem começou há 100 min (faltam 20).
        // Espera: nenhuma notificação.
        startAt(start).andExpect(status().isCreated());
        tripStartedMinutesAgo(100);

        trips.remindTripsNearTheirMaximum();

        assertThat(jdbc.sql("SELECT count(*) FROM notification WHERE account_id = ? AND type = 'TRIP_ENDING'")
                .params(UUID.fromString(accountId)).query(Integer.class).single()).isZero();
    }
}

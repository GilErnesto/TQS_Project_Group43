package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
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
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US8.4 end to end, through HTTP and the real database. The recurring booking is set for every day, two hours from now,
 * so its next start is always within the 24 hours in which it is booked. Not transactional: each test makes its own
 * client, hub, vehicles and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RecurringBookingFlowIT {

    private static final String EVERY_DAY= "[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\",\"SATURDAY\",\"SUNDAY\"]";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RecurringBookingService recurring;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String fuller;
    private String accountId;
    private String email;
    private Instant start;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Recurring Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_BIKE:TOURIST");
        hub= fixtures.hub(client, 10);
        var emptier= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        fixtures.battery(emptier, 60);
        fuller= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        fixtures.battery(fuller, 95);
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
        fixtures.paymentMethod(accountId);
        var at= ZonedDateTime.now(WeeklySchedule.LISBON).plusHours(2).truncatedTo(ChronoUnit.MINUTES);
        start= at.toInstant();
    }

    private String setUp(String hubCode) throws Exception {
        var time= LocalTime.ofInstant(start, WeeklySchedule.LISBON);
        var body= mvc.perform(post("/api/user/recurring-bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"days\":%s,\"time\":\"%s\",\"consent\":true}"
                                .formatted(hubCode, EVERY_DAY, time)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.nextStartAt").value(start.toString()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.id");
    }

    private List<String> bookings() {
        return jdbc.sql("""
                        SELECT v.code || ' ' || b.status || ' ' || coalesce(b.recurring_booking_id::text, '-')
                        FROM booking b JOIN vehicle v ON v.id = b.vehicle_id WHERE b.account_id = ?""")
                .params(UUID.fromString(accountId)).query(String.class).list();
    }

    private List<String> notifications() {
        return jdbc.sql("SELECT type FROM notification WHERE account_id = ? ORDER BY created_at")
                .params(UUID.fromString(accountId)).query(String.class).list();
    }

    @Test
    void theBookingIsMadeWithinTheDayBeforeItsStartWithTheFullestVehicle() throws Exception {
        // Testa: AC1 e AC2 da US8.4 (BR17), de ponta a ponta.
        // Como: recorrente todos os dias daqui a 2 h; dois veículos no hub (60% e 95%); corre a verificação duas vezes.
        // Espera: uma única reserva ACTIVE do veículo com 95%, para a hora pedida, ligada à recorrente; utilizadora avisada.
        var id= setUp(hub);

        recurring.createDueBookings();
        recurring.createDueBookings();

        assertThat(bookings()).containsExactly(fuller + " ACTIVE " + id);
        var startAt= jdbc.sql("SELECT start_at FROM booking WHERE account_id = ?")
                .params(UUID.fromString(accountId)).query(Timestamp.class).single().toInstant();
        assertThat(startAt).isEqualTo(start);
        assertThat(jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(fuller).query(String.class).single())
                .isEqualTo("RESERVED");
        assertThat(notifications()).containsExactly(RecurringBookingService.BOOKED);
    }

    @Test
    void whileTheUserIsOnATripTheBookingWaitsAndIsMadeAfterwards() throws Exception {
        // Testa: BR7 com BR17, a decisão de tentar de novo até a utilizadora estar livre.
        // Como: a utilizadora está numa viagem quando a verificação corre; depois a viagem termina e corre de novo.
        // Espera: primeiro nada (nem aviso); depois a reserva é feita.
        setUp(hub);
        var other= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");
        var trip= fixtures.startTrip(other, hub, accountId);

        recurring.createDueBookings();
        assertThat(bookings()).isEmpty();
        assertThat(notifications()).isEmpty();

        jdbc.sql("UPDATE trip SET status = 'ENDED', ended_at = now(), end_hub_id = start_hub_id WHERE id = ?")
                .params(UUID.fromString(trip)).update();
        recurring.createDueBookings();

        assertThat(bookings()).hasSize(1);
    }

    @Test
    void withoutAnAvailableVehicleTheUserIsToldAndNothingIsBooked() throws Exception {
        // Testa: AC4 da US8.4, sem veículo disponível.
        // Como: os dois veículos do hub estão reservados por outras pessoas.
        // Espera: nenhuma reserva e um aviso RECURRING_SKIPPED, só uma vez.
        jdbc.sql("UPDATE vehicle SET state = 'UNAVAILABLE' WHERE hub_id = (SELECT id FROM hub WHERE code = ?)")
                .params(hub).update();
        setUp(hub);

        recurring.createDueBookings();
        recurring.createDueBookings();

        assertThat(bookings()).isEmpty();
        assertThat(notifications()).containsExactly(RecurringBookingService.SKIPPED);
    }

    @Test
    void aPausedRecurringBookingMakesNoBookingUntilResumed() throws Exception {
        // Testa: AC4, pausar e retomar.
        // Como: a utilizadora pausa a recorrente; corre a verificação; retoma; corre de novo.
        // Espera: nada enquanto em pausa; depois de retomada, a reserva é feita.
        var id= setUp(hub);
        mvc.perform(post("/api/user/recurring-bookings/%s/pause".formatted(id)).with(csrf()).with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));

        recurring.createDueBookings();
        assertThat(bookings()).isEmpty();

        mvc.perform(post("/api/user/recurring-bookings/%s/resume".formatted(id)).with(csrf()).with(user(email).roles("USER")))
                .andExpect(status().isOk());
        recurring.createDueBookings();
        assertThat(bookings()).hasSize(1);
    }

    @Test
    void aRecurringBookingAtAnUnknownHubIsNotFound() throws Exception {
        // Testa: o hub tem de existir.
        // Como: hub inexistente.
        // Espera: 404.
        mvc.perform(post("/api/user/recurring-bookings").with(csrf()).with(user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"NOPE-%s\",\"days\":[\"MONDAY\"],\"time\":\"07:30\",\"consent\":true}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found."));
    }
}

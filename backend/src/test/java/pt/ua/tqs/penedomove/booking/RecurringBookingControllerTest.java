package pt.ua.tqs.penedomove.booking;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@WebMvcTest(RecurringBookingController.class)
@Import(SecurityConfig.class)
class RecurringBookingControllerTest {

    private static final String MARTA= "marta@example.com";
    private static final EnumSet<DayOfWeek> DAYS= EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY);
    private static final RecurringBooking ACTIVE= new RecurringBooking("rb1", "a1", MARTA, "HUB-01", VehicleType.E_BIKE,
            WeeklySchedule.of(DAYS, LocalTime.of(7, 30)), RecurringStatus.ACTIVE, Instant.parse("2026-12-06T10:00:00Z"));
    private static final Instant NEXT= Instant.parse("2026-12-07T07:30:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RecurringBookingService service;

    @Test
    void settingUpARecurringBookingAnswers201() throws Exception {
        // Testa: POST /api/user/recurring-bookings.
        // Como: a Marta pede segundas e quartas às 07:30 no HUB-01, e-bikes, com consentimento.
        // Espera: 201 com os dias, a hora, o fuso, o estado e a próxima reserva; nada sobre a conta.
        given(service.create(MARTA, "HUB-01", VehicleType.E_BIKE, DAYS, LocalTime.of(7, 30), true)).willReturn(ACTIVE);
        given(service.nextStart(ACTIVE)).willReturn(NEXT);

        mvc.perform(post("/api/user/recurring-bookings").with(csrf()).with(user(MARTA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubCode":"HUB-01","vehicleType":"E_BIKE","days":["MONDAY","WEDNESDAY"],
                                 "time":"07:30","consent":true}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("rb1"))
                .andExpect(jsonPath("$.days[0]").value("MONDAY"))
                .andExpect(jsonPath("$.days[1]").value("WEDNESDAY"))
                .andExpect(jsonPath("$.time").value("07:30:00"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Lisbon"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.nextStartAt").value("2026-12-07T07:30:00Z"))
                .andExpect(jsonPath("$.accountId").doesNotExist());
    }

    @Test
    void aRefusalAnswersItsStatusAndMessage() throws Exception {
        // Testa: um pedido recusado pelo service.
        // Como: sem consentimento.
        // Espera: 400 com {"message"}.
        given(service.create(any(), any(), any(), any(), any(), anyBoolean()))
                .willThrow(BookingException.invalid("Confirm that bookings will be made on your behalf."));

        mvc.perform(post("/api/user/recurring-bookings").with(csrf()).with(user(MARTA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-01\",\"days\":[\"MONDAY\"],\"time\":\"07:30\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Confirm that bookings will be made on your behalf."));
    }

    @Test
    void theUsersRecurringBookingsCanBeListed() throws Exception {
        // Testa: GET /api/user/recurring-bookings.
        // Como: a Marta tem rb1.
        // Espera: 200 com rb1.
        given(service.listOf(MARTA)).willReturn(List.of(ACTIVE));

        mvc.perform(get("/api/user/recurring-bookings").with(user(MARTA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("rb1"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"));
    }

    @Test
    void aRecurringBookingCanBePausedResumedAndDeleted() throws Exception {
        // Testa: AC4, pausar, retomar e apagar.
        // Como: a Marta pausa, retoma e apaga rb1.
        // Espera: 200 PAUSED sem próxima reserva, 200 ACTIVE, 204.
        var paused= new RecurringBooking("rb1", "a1", MARTA, "HUB-01", null, ACTIVE.schedule(), RecurringStatus.PAUSED,
                ACTIVE.handledUntil());
        given(service.pause(MARTA, "rb1")).willReturn(paused);
        given(service.resume(MARTA, "rb1")).willReturn(ACTIVE);

        mvc.perform(post("/api/user/recurring-bookings/rb1/pause").with(csrf()).with(user(MARTA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.nextStartAt").doesNotExist());
        mvc.perform(post("/api/user/recurring-bookings/rb1/resume").with(csrf()).with(user(MARTA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(delete("/api/user/recurring-bookings/rb1").with(csrf()).with(user(MARTA).roles("USER")))
                .andExpect(status().isNoContent());
        verify(service).delete(MARTA, "rb1");
    }

    @Test
    void onlyUsersHaveRecurringBookings() throws Exception {
        // Testa: as recorrentes são só para utilizadores.
        // Como: um técnico tenta listar; um pedido sem sessão também.
        // Espera: 403 e 401, e o service não é chamado.
        mvc.perform(get("/api/user/recurring-bookings").with(user("sofia@penedomove.pt").roles("TECHNICIAN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/user/recurring-bookings"))
                .andExpect(status().isUnauthorized());
        verify(service, never()).listOf(any());
    }
}

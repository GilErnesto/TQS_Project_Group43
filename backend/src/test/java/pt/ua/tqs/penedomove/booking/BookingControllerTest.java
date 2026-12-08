package pt.ua.tqs.penedomove.booking;

import static org.mockito.ArgumentMatchers.any;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.UserProfile;

@WebMvcTest(BookingController.class)
@Import(SecurityConfig.class)
class BookingControllerTest {

    private static final String EMMA= "emma@example.com";
    private static final Booking BOOKING= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST,
            BookingStatus.ACTIVE, Instant.parse("2026-12-06T10:00:00Z"), Instant.parse("2026-12-06T10:20:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BookingService service;

    @Test
    void bookingAnswers201WithTheBooking() throws Exception {
        // Testa: POST /api/user/bookings reserva o veículo pedido.
        // Como: a Emma envia {vehicleCode: "EB-001"}; o service devolve a reserva b1.
        // Espera: 201 com id, veículo, hub, estado e o fim da reserva; nada sobre a conta ou o rule set.
        given(service.book(EMMA, "EB-001", null)).willReturn(BOOKING);

        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"EB-001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("b1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.hubCode").value("HUB-01"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.startAt").value("2026-12-06T10:00:00Z"))
                .andExpect(jsonPath("$.holdUntil").value("2026-12-06T10:20:00Z"))
                .andExpect(jsonPath("$.accountId").doesNotExist())
                .andExpect(jsonPath("$.ruleSetId").doesNotExist());
    }

    @Test
    void aRefusedBookingAnswersItsStatusAndMessage() throws Exception {
        // Testa: uma reserva recusada pelo service.
        // Como: o veículo já foi reservado por outra pessoa.
        // Espera: 409 com {"message": ...}.
        given(service.book(EMMA, "EB-001", null)).willThrow(
                BookingException.conflict("The vehicle is not available. Someone else may have just booked it."));

        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"EB-001\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is not available. Someone else may have just booked it."));
    }

    @Test
    void anUnreadableBodyAnswers400WithoutRepeatingIt() throws Exception {
        // Testa: corpo que não é JSON válido.
        // Como: a Emma envia "{vehicleCode:".
        // Espera: 400 com uma mensagem fixa e o service não é chamado.
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{vehicleCode:"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is not valid."));
        verify(service, never()).book(any(), any(), any());
    }

    @Test
    void theActiveBookingCanBeRead() throws Exception {
        // Testa: GET /api/user/bookings/current.
        // Como: a Emma tem a reserva b1.
        // Espera: 200 com b1.
        given(service.current(EMMA)).willReturn(Optional.of(BOOKING));

        mvc.perform(get("/api/user/bookings/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("b1"));
    }

    @Test
    void withoutAnActiveBookingTheCurrentOneIsNotFound() throws Exception {
        // Testa: GET /api/user/bookings/current sem reserva.
        // Como: a Emma não tem reserva ativa.
        // Espera: 404 com mensagem.
        given(service.current(EMMA)).willReturn(Optional.empty());

        mvc.perform(get("/api/user/bookings/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("You have no active booking."));
    }

    @Test
    void aBookingForLaterSendsItsStartTime() throws Exception {
        // Testa: US8.3, reserva antecipada pela API.
        // Como: a Emma envia {vehicleCode, startAt} para as 18:00.
        // Espera: o service recebe a hora de início; 201 com startAt.
        var start= Instant.parse("2026-12-06T18:00:00Z");
        given(service.book(EMMA, "EB-001", start)).willReturn(new Booking("b1", "a1", "EB-001", "HUB-01", "r1",
                UserProfile.RESIDENT, BookingStatus.ACTIVE, start, start.plusSeconds(1200)));

        mvc.perform(post("/api/user/bookings").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"EB-001\",\"startAt\":\"2026-12-06T18:00:00Z\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startAt").value("2026-12-06T18:00:00Z"))
                .andExpect(jsonPath("$.holdUntil").value("2026-12-06T18:20:00Z"));
    }

    @Test
    void cancellingAnswersTheFee() throws Exception {
        // Testa: DELETE /api/user/bookings/current cancela a reserva.
        // Como: o service cancela b1 com a taxa de 4.00 €.
        // Espera: 200 com a reserva, o veículo e a taxa.
        given(service.cancel(EMMA)).willReturn(
                new Cancellation("b1", "EB-001", Instant.parse("2026-12-06T10:05:00Z"), new BigDecimal("4.00")));

        mvc.perform(delete("/api/user/bookings/current").with(csrf()).with(user(EMMA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value("b1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.fee").value(4.00));
    }

    @Test
    void onlyUsersCanBook() throws Exception {
        // Testa: as reservas são só para utilizadores.
        // Como: um técnico tenta reservar; um pedido sem sessão também.
        // Espera: 403 para o técnico, 401 sem sessão, e o service não é chamado.
        mvc.perform(post("/api/user/bookings").with(csrf()).with(user("sofia@penedomove.pt").roles("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"EB-001\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/user/bookings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vehicleCode\":\"EB-001\"}"))
                .andExpect(status().isUnauthorized());
        verify(service, never()).book(any(), any(), any());
    }
}

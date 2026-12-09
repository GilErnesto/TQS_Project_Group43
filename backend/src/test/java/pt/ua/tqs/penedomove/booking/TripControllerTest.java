package pt.ua.tqs.penedomove.booking;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.UserProfile;

@WebMvcTest(TripController.class)
@Import(SecurityConfig.class)
class TripControllerTest {

    private static final String EMMA= "emma@example.com";
    private static final Instant START= Instant.parse("2026-12-06T10:00:00Z");
    private static final Trip ACTIVE= new Trip("t1", "a1", "b1", "EB-001", "r1", UserProfile.TOURIST, "HUB-01",
            TripStatus.ACTIVE, START, null, null, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TripService service;

    @Test
    void startingATripAnswers201WithoutAFare() throws Exception {
        // Testa: POST /api/user/trips inicia a viagem no hub indicado.
        // Como: a Emma está no HUB-01; o service devolve a viagem t1.
        // Espera: 201 com o veículo, o hub e a hora de início, e sem valores ainda.
        given(service.start(EMMA, "HUB-01", null)).willReturn(ACTIVE);

        mvc.perform(post("/api/user/trips").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"HUB-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.startHubCode").value("HUB-01"))
                .andExpect(jsonPath("$.startedAt").value("2026-12-06T10:00:00Z"))
                .andExpect(jsonPath("$.finalAmount").isEmpty());
    }

    @Test
    void anImmediateUseSendsTheVehicle() throws Exception {
        // Testa: US8.3, uso imediato sem reserva pela API.
        // Como: a Emma envia {hubCode, vehicleCode}.
        // Espera: o service recebe o veículo; 201.
        given(service.start(EMMA, "HUB-01", "EB-001")).willReturn(ACTIVE);

        mvc.perform(post("/api/user/trips").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"HUB-01\",\"vehicleCode\":\"EB-001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"));
    }

    @Test
    void endingATripAnswersTheReceipt() throws Exception {
        // Testa: POST /api/user/trips/current/end devolve o recibo.
        // Como: a viagem acabou no HUB-02 com 135 min, 5 deles extra.
        // Espera: 200 com minutos, tarifa, tempo extra e total.
        var fare= Fare.of(START, START.plusSeconds(135 * 60), 120, java.time.Duration.ofMinutes(10),
                new BigDecimal("0.15"), new BigDecimal("0.40"));
        given(service.end(EMMA, "HUB-02")).willReturn(ACTIVE.ended("HUB-02", START.plusSeconds(135 * 60), fare));

        mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENDED"))
                .andExpect(jsonPath("$.endHubCode").value("HUB-02"))
                .andExpect(jsonPath("$.endedAt").value("2026-12-06T12:15:00Z"))
                .andExpect(jsonPath("$.billedMinutes").value(135))
                .andExpect(jsonPath("$.overtimeMinutes").value(5))
                .andExpect(jsonPath("$.pricePerMinute").value(0.15))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.40))
                .andExpect(jsonPath("$.normalAmount").value(19.50))
                .andExpect(jsonPath("$.overtimeAmount").value(2.00))
                .andExpect(jsonPath("$.finalAmount").value(21.50));
    }

    @Test
    void aRefusedEndAnswersItsStatusAndMessage() throws Exception {
        // Testa: terminar num hub cheio.
        // Como: o service recusa com 409.
        // Espera: 409 com a mensagem.
        given(service.end(EMMA, "HUB-02")).willThrow(
                BookingException.conflict("The hub has no free space. End the trip at another hub."));

        mvc.perform(post("/api/user/trips/current/end").with(csrf()).with(user(EMMA).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub has no free space. End the trip at another hub."));
    }

    @Test
    void theTripInProgressCanBeRead() throws Exception {
        // Testa: GET /api/user/trips/current, com e sem viagem.
        // Como: primeiro a Emma está na viagem t1, depois não.
        // Espera: 200 com t1, depois 404.
        given(service.current(EMMA)).willReturn(Optional.of(ACTIVE), Optional.empty());

        mvc.perform(get("/api/user/trips/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("t1"));
        mvc.perform(get("/api/user/trips/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("You have no trip in progress."));
    }

    @Test
    void theTripInProgressShowsWhereTheVehicleIs() throws Exception {
        // Testa: GET /api/user/trips/current traz a última posição do veículo, para o mapa do utilizador.
        // Como: a Emma está na viagem t1 e o serviço sabe a posição do EB-001; noutro pedido ainda não há posição.
        // Espera: vehiclePosition com lat e lon; sem posição, vehiclePosition null.
        given(service.current(EMMA)).willReturn(Optional.of(ACTIVE));
        given(service.vehiclePosition(ACTIVE)).willReturn(Optional.of(new Location(41.5123, -7.6401)), Optional.empty());

        mvc.perform(get("/api/user/trips/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehiclePosition.lat").value(41.5123))
                .andExpect(jsonPath("$.vehiclePosition.lon").value(-7.6401));
        mvc.perform(get("/api/user/trips/current").with(user(EMMA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehiclePosition").isEmpty());
    }
}

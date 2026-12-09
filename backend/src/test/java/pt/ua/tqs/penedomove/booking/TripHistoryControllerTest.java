package pt.ua.tqs.penedomove.booking;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(TripController.class)
@Import(SecurityConfig.class)
class TripHistoryControllerTest {

    private static final String MARTA= "marta@example.com";
    private static final PastTrip TRIP= new PastTrip("t1", "ES-002", "HUB-01", "HUB-02",
            Instant.parse("2026-11-20T07:30:00Z"), Instant.parse("2026-11-20T07:52:00Z"), 22,
            new BigDecimal("0.00"), new BigDecimal("3.30"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TripService service;

    @Test
    void theMonthShowsEachTripAndTheTotals() throws Exception {
        // Testa: US8.5, GET /api/user/trips?month= devolve as viagens do mês e os totais.
        // Como: o service devolve uma viagem de novembro de 3.30 €.
        // Espera: 200 com o mês, data, hubs, veículo, minutos, tempo extra, valor e os totais.
        given(service.history(MARTA, YearMonth.of(2026, 11)))
                .willReturn(new TripMonth("2026-11", List.of(TRIP), 1, new BigDecimal("3.30")));

        mvc.perform(get("/api/user/trips").param("month", "2026-11").with(user(MARTA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-11"))
                .andExpect(jsonPath("$.totalTrips").value(1))
                .andExpect(jsonPath("$.totalCharged").value(3.30))
                .andExpect(jsonPath("$.trips[0].id").value("t1"))
                .andExpect(jsonPath("$.trips[0].vehicleCode").value("ES-002"))
                .andExpect(jsonPath("$.trips[0].startHubCode").value("HUB-01"))
                .andExpect(jsonPath("$.trips[0].endHubCode").value("HUB-02"))
                .andExpect(jsonPath("$.trips[0].startedAt").value("2026-11-20T07:30:00Z"))
                .andExpect(jsonPath("$.trips[0].endedAt").value("2026-11-20T07:52:00Z"))
                .andExpect(jsonPath("$.trips[0].billedMinutes").value(22))
                .andExpect(jsonPath("$.trips[0].overtimeAmount").value(0.00))
                .andExpect(jsonPath("$.trips[0].finalAmount").value(3.30));
    }

    @Test
    void withoutAMonthTheServiceChoosesTheCurrentOne() throws Exception {
        // Testa: o mês é opcional.
        // Como: GET sem month; o service recebe null e escolhe o mês atual.
        // Espera: 200 com a resposta do service.
        given(service.history(MARTA, null)).willReturn(new TripMonth("2026-12", List.of(), 0, BigDecimal.ZERO));

        mvc.perform(get("/api/user/trips").with(user(MARTA).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.trips").isEmpty())
                .andExpect(jsonPath("$.totalTrips").value(0));
    }

    @Test
    void aMonthThatCannotBeReadIs400() throws Exception {
        // Testa: um mês mal escrito.
        // Como: GET com month=novembro.
        // Espera: 400 e o service não é chamado.
        mvc.perform(get("/api/user/trips").param("month", "novembro").with(user(MARTA).roles("USER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}

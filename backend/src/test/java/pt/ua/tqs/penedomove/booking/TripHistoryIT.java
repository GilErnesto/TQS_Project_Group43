package pt.ua.tqs.penedomove.booking;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * US8.5 through HTTP and the real database: a user's trips and no-show fees of one month. Not transactional: each test
 * makes its own client, hubs, vehicle and user with random codes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TripHistoryIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String start;
    private String destination;
    private String vehicle;
    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Trip History Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_BIKE:TOURIST");
        start= fixtures.hub(client, 10);
        destination= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, start, "E_BIKE", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
    }

    @Test
    void theMonthShowsItsEndedTripsAndNoShowFeesNewestFirst() throws Exception {
        // Testa: AC da US8.5, de ponta a ponta.
        // Como: em dezembro duas viagens terminadas (dia 2 e dia 10) e uma taxa de no-show; em novembro outra viagem;
        // a taxa reembolsada de dezembro e a viagem de outro utilizador não contam.
        // Espera: só as duas viagens de dezembro, a mais recente primeiro, a taxa de 2.00 € e o total de 9.70 €.
        fixtures.endedTrip(accountId, vehicle, start, destination, Instant.parse("2026-12-02T09:00:00Z"), 30, "4.50");
        fixtures.endedTrip(accountId, vehicle, destination, start, Instant.parse("2026-12-10T18:00:00Z"), 21, "3.20");
        fixtures.endedTrip(accountId, vehicle, start, destination, Instant.parse("2026-11-28T09:00:00Z"), 10, "1.50");
        fixtures.noShowFee(accountId, vehicle, start, Instant.parse("2026-12-05T08:20:00Z"), "2.00", "PAID");
        fixtures.noShowFee(accountId, vehicle, start, Instant.parse("2026-12-06T08:20:00Z"), "2.00", "REFUNDED");
        fixtures.endedTrip(fixtures.user(), vehicle, start, destination, Instant.parse("2026-12-03T09:00:00Z"), 5, "0.75");

        mvc.perform(get("/api/user/trips").param("month", "2026-12").with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.tripCount").value(2))
                .andExpect(jsonPath("$.trips[0].startedAt").value("2026-12-10T18:00:00Z"))
                .andExpect(jsonPath("$.trips[0].startHubCode").value(destination))
                .andExpect(jsonPath("$.trips[0].endHubCode").value(start))
                .andExpect(jsonPath("$.trips[0].vehicleCode").value(vehicle))
                .andExpect(jsonPath("$.trips[0].vehicleType").value("E_BIKE"))
                .andExpect(jsonPath("$.trips[0].billedMinutes").value(21))
                .andExpect(jsonPath("$.trips[0].finalAmount").value(3.20))
                .andExpect(jsonPath("$.trips[1].startedAt").value("2026-12-02T09:00:00Z"))
                .andExpect(jsonPath("$.noShowFees.length()").value(1))
                .andExpect(jsonPath("$.noShowFees[0].hubCode").value(start))
                .andExpect(jsonPath("$.noShowFees[0].amount").value(2.00))
                .andExpect(jsonPath("$.tripsTotal").value(7.70))
                .andExpect(jsonPath("$.noShowFeesTotal").value(2.00))
                .andExpect(jsonPath("$.totalCharged").value(9.70));
    }

    @Test
    void aTripBelongsToTheMonthItStartedInInLisbon() throws Exception {
        // Testa: os meses contam-se na hora de Lisboa.
        // Como: uma viagem começa a 31/7 às 23:30 UTC, já 1 de agosto em Lisboa (UTC+1 no verão).
        // Espera: aparece em agosto e não em julho.
        fixtures.endedTrip(accountId, vehicle, start, destination, Instant.parse("2026-07-31T23:30:00Z"), 10, "1.50");

        mvc.perform(get("/api/user/trips").param("month", "2026-08").with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripCount").value(1));
        mvc.perform(get("/api/user/trips").param("month", "2026-07").with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripCount").value(0))
                .andExpect(jsonPath("$.totalCharged").value(0));
    }

    @Test
    void aTripStillGoingIsNotInTheHistory() throws Exception {
        // Testa: só as viagens terminadas entram no histórico.
        // Como: a utilizadora tem uma viagem em curso, começada agora.
        // Espera: o mês atual não tem viagens.
        fixtures.startTrip(vehicle, start, accountId);

        mvc.perform(get("/api/user/trips").with(user(email).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripCount").value(0));
    }

    @Test
    void aMonthInAnotherFormAnswers400() throws Exception {
        // Testa: o mês inválido é recusado pela API.
        // Como: month=dezembro.
        // Espera: 400 com a mensagem.
        mvc.perform(get("/api/user/trips").param("month", "dezembro").with(user(email).roles("USER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The month must be in the form yyyy-MM, for example 2026-12."));
    }
}

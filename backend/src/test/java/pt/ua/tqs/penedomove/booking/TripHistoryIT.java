package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class TripHistoryIT {

    @Autowired
    private TripService trips;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String start;
    private String end;
    private String vehicle;
    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Trip History Org " + UUID.randomUUID());
        start= fixtures.hub(client, 10);
        end= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, start, "E_SCOOTER", "AVAILABLE");
        accountId= fixtures.user();
        email= Fixtures.emailOf(accountId);
    }

    private String trip(String account, String startedAt, int minutes, String overtime, String total) {
        var from= Instant.parse(startedAt);
        return fixtures.endedTrip(vehicle, start, end, account, from, from.plusSeconds(minutes * 60L), minutes,
                new BigDecimal(overtime), new BigDecimal(total));
    }

    @Test
    void theMonthHasTheUsersEndedTripsNewestFirstWithTheirTotals() {
        // Testa: US8.5 AC1 e AC3, as viagens terminadas do mês com os totais.
        // Como: a utilizadora tem duas viagens em novembro e uma em dezembro; outra pessoa tem uma em novembro.
        // Espera: novembro traz as duas dela, da mais recente para a mais antiga, com hubs, minutos e valores, 2 viagens e 7.80 €.
        var first= trip(accountId, "2026-11-03T08:00:00Z", 20, "0.00", "3.00");
        var second= trip(accountId, "2026-11-25T18:00:00Z", 30, "0.30", "4.80");
        trip(accountId, "2026-12-02T08:00:00Z", 10, "0.00", "1.50");
        trip(fixtures.user(), "2026-11-10T08:00:00Z", 15, "0.00", "2.25");

        var month= trips.history(email, YearMonth.of(2026, 11));

        assertThat(month.month()).isEqualTo("2026-11");
        assertThat(month.trips()).extracting(PastTrip::id).containsExactly(second, first);
        var latest= month.trips().getFirst();
        assertThat(latest.vehicleCode()).isEqualTo(vehicle);
        assertThat(latest.startHubCode()).isEqualTo(start);
        assertThat(latest.endHubCode()).isEqualTo(end);
        assertThat(latest.startedAt()).isEqualTo(Instant.parse("2026-11-25T18:00:00Z"));
        assertThat(latest.endedAt()).isEqualTo(Instant.parse("2026-11-25T18:30:00Z"));
        assertThat(latest.billedMinutes()).isEqualTo(30);
        assertThat(latest.overtimeAmount()).isEqualByComparingTo("0.30");
        assertThat(latest.finalAmount()).isEqualByComparingTo("4.80");
        assertThat(month.totalTrips()).isEqualTo(2);
        assertThat(month.totalCharged()).isEqualByComparingTo("7.80");
    }

    @Test
    void theMonthFollowsLisbonTimeAndLeavesOutTripsInProgress() {
        // Testa: AC2, o mês na hora de Lisboa, e que uma viagem ativa não conta.
        // Como: uma viagem às 23:30 UTC de 30 de junho (00:30 de 1 de julho em Lisboa) e outra ainda ativa.
        // Espera: a viagem conta em julho e não em junho; a ativa não aparece.
        var night= trip(accountId, "2026-06-30T23:30:00Z", 20, "0.00", "3.00");
        fixtures.startTrip(fixtures.vehicle(client, start, "E_BIKE", "IN_USE"), start, accountId);

        assertThat(trips.history(email, YearMonth.of(2026, 7)).trips()).extracting(PastTrip::id).containsExactly(night);
        assertThat(trips.history(email, YearMonth.of(2026, 6)).trips()).isEmpty();
    }

    @Test
    void aMonthWithoutTripsHasZeroTotals() {
        // Testa: um mês sem viagens.
        // Como: a utilizadora não tem viagens em agosto.
        // Espera: lista vazia, 0 viagens e 0 €.
        var month= trips.history(email, YearMonth.of(2026, 8));

        assertThat(month.trips()).isEmpty();
        assertThat(month.totalTrips()).isZero();
        assertThat(month.totalCharged()).isEqualByComparingTo("0");
    }

    @Test
    void withoutAMonthItIsTheCurrentMonthInLisbon() {
        // Testa: sem mês, o histórico é o do mês atual em Lisboa.
        // Como: pede o histórico com o mês a null.
        // Espera: o mês devolvido é o mês atual em Europe/Lisbon.
        assertThat(trips.history(email, null).month())
                .isEqualTo(YearMonth.now(ZoneId.of("Europe/Lisbon")).toString());
    }
}

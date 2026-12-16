package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class TripHistoryServiceTest {

    private static final String EMMA= "emma@example.com";
    private static final Account ACCOUNT= new Account("a1", "Emma", EMMA, "hash", Role.USER, null, AccountStatus.ACTIVE);
    // 31 July 23:30 UTC is already 1 August in Lisbon (summer time, UTC+1)
    private static final Instant NOW= Instant.parse("2026-07-31T23:30:00Z");

    private TripHistoryRepository history;
    private TripHistoryService service;

    @BeforeEach
    void setUp() {
        history= mock(TripHistoryRepository.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMMA)).willReturn(Optional.of(ACCOUNT));
        service= new TripHistoryService(history, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static TripHistory.PastTrip trip(String id, String amount) {
        var start= Instant.parse("2026-08-02T09:00:00Z");
        return new TripHistory.PastTrip(id, start, start.plusSeconds(600), "HUB-01", "HUB-02", "EB-001",
                VehicleType.E_BIKE, 10, 0, BigDecimal.ZERO.setScale(2), new BigDecimal(amount));
    }

    @Test
    void withoutAMonthTheCurrentMonthInLisbonIsShown() {
        // Testa: sem mês, mostra o mês atual na hora de Lisboa.
        // Como: agora são 23:30 UTC de 31 de julho, já 1 de agosto em Lisboa.
        // Espera: agosto, de 1/8 00:00 a 1/9 00:00 hora de Lisboa (23:00 UTC do dia anterior).
        var from= Instant.parse("2026-07-31T23:00:00Z");
        var to= Instant.parse("2026-08-31T23:00:00Z");
        given(history.endedTrips("a1", from, to)).willReturn(List.of());
        given(history.noShowFees("a1", from, to)).willReturn(List.of());

        var month= service.monthOf(EMMA, null);

        assertThat(month.month()).isEqualTo(YearMonth.of(2026, 8));
        assertThat(month.tripCount()).isZero();
        assertThat(month.totalCharged()).isEqualByComparingTo("0");
    }

    @Test
    void theTotalsAddUpTheTripsAndTheNoShowFees() {
        // Testa: AC da US8.5, o total cobrado no mês inclui as viagens e as taxas de no-show, em separado.
        // Como: duas viagens de 4.50 € e 1.20 € e uma taxa de no-show de 2.00 € em dezembro (inverno, UTC+0).
        // Espera: 2 viagens, 5.70 € em viagens, 2.00 € em no-shows e 7.70 € no total.
        var from= Instant.parse("2026-12-01T00:00:00Z");
        var to= Instant.parse("2027-01-01T00:00:00Z");
        given(history.endedTrips("a1", from, to)).willReturn(List.of(trip("t2", "1.20"), trip("t1", "4.50")));
        given(history.noShowFees("a1", from, to)).willReturn(List.of(new TripHistory.NoShowFee(
                "b1", "ES-001", "HUB-01", Instant.parse("2026-12-03T10:00:00Z"), new BigDecimal("2.00"))));

        var month= service.monthOf(EMMA, " 2026-12 ");

        assertThat(month.month()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(month.trips()).extracting(TripHistory.PastTrip::id).containsExactly("t2", "t1");
        assertThat(month.tripCount()).isEqualTo(2);
        assertThat(month.tripsTotal()).isEqualByComparingTo("5.70");
        assertThat(month.noShowFeesTotal()).isEqualByComparingTo("2.00");
        assertThat(month.totalCharged()).isEqualByComparingTo("7.70");
    }

    @Test
    void aMonthInAnotherFormIsRefused() {
        // Testa: o mês tem de vir como yyyy-MM.
        // Como: o pedido traz "12-2026".
        // Espera: 400 com a forma esperada; a base de dados não é consultada.
        assertThatThrownBy(() -> service.monthOf(EMMA, "12-2026"))
                .isInstanceOfSatisfying(BookingException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getMessage()).isEqualTo("The month must be in the form yyyy-MM, for example 2026-12.");
                });
        verifyNoInteractions(history);
    }

    @Test
    void anUnknownAccountIsAnError() {
        // Testa: um utilizador autenticado sem conta é um erro interno, não um histórico vazio.
        // Como: o email não existe.
        // Espera: IllegalStateException; nada é consultado.
        assertThatThrownBy(() -> service.monthOf("ghost@example.com", "2026-12"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(history);
    }
}

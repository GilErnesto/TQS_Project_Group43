package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeRepository;
import pt.ua.tqs.penedomove.payment.NewCharge;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry.HubSlot;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

class TripServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-06T12:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-06T12:00:00.123456Z");
    private static final String EMMA= "emma@example.com";
    private static final Account ACCOUNT= new Account("a1", "Emma", EMMA, "hash", Role.USER, null, AccountStatus.ACTIVE);
    private static final RuleSet RULES= new RuleSet("r1", "c1", 120, new BigDecimal("0.40"), new BigDecimal("4.00"));
    private static final Booking BOOKING= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST,
            BookingStatus.ACTIVE, NOW.minusSeconds(300), NOW.plusSeconds(900));
    private static final Trip TRIP= new Trip("t1", "a1", "b1", "EB-001", "r1", UserProfile.TOURIST, "HUB-01",
            TripStatus.ACTIVE, NOW_MICROS.minus(Duration.ofMinutes(30)), null, null, null);

    private BookingRepository bookings;
    private BookingService bookingRules;
    private TripRepository trips;
    private VehicleUse vehicles;
    private ChargeRepository charges;
    private NotificationRepository notifications;
    private ApplicationEventPublisher events;
    private TripService service;

    @BeforeEach
    void setUp() {
        bookings= mock(BookingRepository.class);
        bookingRules= mock(BookingService.class);
        trips= mock(TripRepository.class);
        var accounts= mock(AccountRepository.class);
        vehicles= mock(VehicleUse.class);
        charges= mock(ChargeRepository.class);
        notifications= mock(NotificationRepository.class);
        events= mock(ApplicationEventPublisher.class);
        service= new TripService(bookings, bookingRules, trips, accounts, vehicles, charges, notifications, events,
                Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(10), Duration.ofMinutes(10), Duration.ofMinutes(30));
        given(accounts.findByEmail(EMMA)).willReturn(Optional.of(ACCOUNT));
        given(bookings.activeOf("a1")).willReturn(Optional.of(BOOKING));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(BOOKING));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(RULES));
        given(trips.activeOf("a1")).willReturn(Optional.of(TRIP));
        given(trips.lockIfActive("t1")).willReturn(Optional.of(TRIP));
        given(trips.tariff("r1", VehicleType.E_BIKE, UserProfile.TOURIST)).willReturn(Optional.of(new BigDecimal("0.15")));
        given(vehicles.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 10, 3)));
        given(charges.add(any())).willReturn("ch1");
    }

    private RegisteredVehicle vehicle(VehicleState state, String hubCode) {
        var vehicle= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", hubCode, state, 80, NOW);
        given(vehicles.lock("EB-001")).willReturn(Optional.of(vehicle));
        return vehicle;
    }

    private static void refused(Runnable action, HttpStatus status, String message) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BookingException.class)
                .hasMessage(message)
                .extracting(e -> ((BookingException) e).status())
                .isEqualTo(status);
    }

    @Test
    void theTripStartsAtTheHubOfTheBookedVehicle() {
        // Testa: AC1 e AC2 da US8.2, iniciar a viagem da reserva no hub do veículo.
        // Como: reserva b1 válida; EB-001 RESERVED no HUB-01; a Emma está no "hub-01".
        // Espera: viagem ACTIVE com a reserva, o rule set e o perfil dela, iniciada agora; reserva STARTED; veículo em uso.
        var vehicle= vehicle(VehicleState.RESERVED, "HUB-01");

        var trip= service.start(EMMA, " hub-01 ", null);

        assertThat(trip.status()).isEqualTo(TripStatus.ACTIVE);
        assertThat(trip.accountId()).isEqualTo("a1");
        assertThat(trip.bookingId()).isEqualTo("b1");
        assertThat(trip.vehicleCode()).isEqualTo("EB-001");
        assertThat(trip.ruleSetId()).isEqualTo("r1");
        assertThat(trip.profile()).isEqualTo(UserProfile.TOURIST);
        assertThat(trip.startHubCode()).isEqualTo("HUB-01");
        assertThat(trip.startedAt()).isEqualTo(NOW_MICROS);
        verify(bookings).close("b1", BookingStatus.STARTED, NOW_MICROS);
        verify(vehicles).startTrip(vehicle, EMMA, NOW_MICROS);
        verify(trips).add(trip);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings= {"", " "})
    void theHubIsRequired(String hub) {
        // Testa: pedido sem hub.
        // Como: hub nulo ou vazio, ao iniciar e ao terminar.
        // Espera: 400.
        refused(() -> service.start(EMMA, hub, null), HttpStatus.BAD_REQUEST, "The hub code is required.");
        refused(() -> service.end(EMMA, hub), HttpStatus.BAD_REQUEST, "The hub code is required.");
    }

    @Test
    void withoutABookingNoTripStarts() {
        // Testa: AC1, só quem reservou inicia a viagem.
        // Como: a Emma não tem reserva ativa nem escolhe um veículo.
        // Espera: 409 a explicar as duas opções.
        given(bookings.activeOf("a1")).willReturn(Optional.empty());

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT,
                "You have no active booking. Book a vehicle, or choose an available vehicle to use now.");
        verify(trips, never()).add(any());
    }

    @Test
    void withoutABookingAnAvailableVehicleCanBeUsedNow() {
        // Testa: AC2 da US8.3, uso imediato sem reserva.
        // Como: a Emma não tem reserva; EB-001 AVAILABLE no HUB-01 passa as regras de reserva; ela está no HUB-01.
        // Espera: viagem ACTIVE sem reserva, com o rule set em vigor e o perfil dela; o veículo entra em uso.
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        var vehicle= new RegisteredVehicle("EB-002", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", VehicleState.AVAILABLE, 80, NOW);
        given(bookingRules.eligible(EMMA, "EB-002"))
                .willReturn(new BookingService.Eligible(ACCOUNT, vehicle, UserProfile.RESIDENT, RULES));

        var trip= service.start(EMMA, "HUB-01", " EB-002 ");

        assertThat(trip.bookingId()).isNull();
        assertThat(trip.vehicleCode()).isEqualTo("EB-002");
        assertThat(trip.ruleSetId()).isEqualTo("r1");
        assertThat(trip.profile()).isEqualTo(UserProfile.RESIDENT);
        assertThat(trip.startedAt()).isEqualTo(NOW_MICROS);
        verify(vehicles).startTrip(vehicle, EMMA, NOW_MICROS);
        verify(trips).add(trip);
        verify(bookings, never()).close(any(), any(), any());
    }

    @Test
    void anImmediateUseStartsOnlyAtTheVehiclesHub() {
        // Testa: uso imediato noutro hub.
        // Como: EB-002 está no HUB-01; a Emma diz estar no HUB-02.
        // Espera: 409 com o hub certo; o veículo não muda.
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        var vehicle= new RegisteredVehicle("EB-002", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", VehicleState.AVAILABLE, 80, NOW);
        given(bookingRules.eligible(EMMA, "EB-002"))
                .willReturn(new BookingService.Eligible(ACCOUNT, vehicle, UserProfile.TOURIST, RULES));

        refused(() -> service.start(EMMA, "HUB-02", "EB-002"), HttpStatus.CONFLICT,
                "The vehicle is not at this hub. It is at HUB-01.");
        verify(vehicles, never()).startTrip(any(), any(), any());
    }

    @Test
    void anImmediateUseFollowsTheBookingRules() {
        // Testa: o uso imediato segue as regras da reserva (pagamento, perfil, bateria, BR7).
        // Como: as regras de reserva recusam o veículo.
        // Espera: a mesma recusa e nenhuma viagem.
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        given(bookingRules.eligible(EMMA, "EB-002"))
                .willThrow(BookingException.conflict("The vehicle's battery is too low to book it."));

        refused(() -> service.start(EMMA, "HUB-01", "EB-002"), HttpStatus.CONFLICT,
                "The vehicle's battery is too low to book it.");
        verify(trips, never()).add(any());
    }

    @Test
    void anImmediateUseThatLosesTheRaceIsRefusedClearly() {
        // Testa: dois usos imediatos do mesmo veículo ao mesmo tempo.
        // Como: a base de dados recusa a segunda viagem ativa.
        // Espera: 409 com mensagem clara.
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        var vehicle= new RegisteredVehicle("EB-002", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", VehicleState.AVAILABLE, 80, NOW);
        given(bookingRules.eligible(EMMA, "EB-002"))
                .willReturn(new BookingService.Eligible(ACCOUNT, vehicle, UserProfile.TOURIST, RULES));
        willThrow(new DuplicateKeyException("trip_active_account_idx")).given(trips).add(any());

        refused(() -> service.start(EMMA, "HUB-01", "EB-002"), HttpStatus.CONFLICT,
                "You already have an active booking or trip.");
    }

    @Test
    void withABookingOnlyTheBookedVehicleCanBeUsed() {
        // Testa: BR7, com reserva não se usa outro veículo.
        // Como: a Emma reservou EB-001 e pede EB-002.
        // Espera: 409 a indicar o veículo reservado.
        refused(() -> service.start(EMMA, "HUB-01", "EB-002"), HttpStatus.CONFLICT,
                "You have booked vehicle EB-001. Use it, or cancel the booking first.");
        verify(bookingRules, never()).eligible(any(), any());
    }

    @Test
    void namingTheBookedVehicleStartsTheTripOfTheBooking() {
        // Testa: o código do veículo reservado é aceite.
        // Como: a Emma reservou EB-001 e pede EB-001.
        // Espera: a viagem da reserva.
        vehicle(VehicleState.RESERVED, "HUB-01");

        var trip= service.start(EMMA, "HUB-01", "EB-001");

        assertThat(trip.bookingId()).isEqualTo("b1");
    }

    @Test
    void aBookingThatEndedMeanwhileStartsNoTrip() {
        // Testa: a reserva expirou ou foi cancelada entre a leitura e o bloqueio.
        // Como: b1 já não está ativa ao bloquear.
        // Espera: 409.
        vehicle(VehicleState.RESERVED, "HUB-01");
        given(bookings.lockIfActive("b1")).willReturn(Optional.empty());

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT, "You have no active booking. Book a vehicle first.");
    }

    @Test
    void anExpiredHoldStartsNoTrip() {
        // Testa: AC1, só enquanto a reserva é válida.
        // Como: b1 terminou agora mesmo, ainda antes da verificação a expirar.
        // Espera: 409 e o veículo não muda.
        vehicle(VehicleState.RESERVED, "HUB-01");
        var ended= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE,
                NOW_MICROS.minus(Duration.ofMinutes(20)), NOW_MICROS);
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(ended));

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT, "Your booking has expired.");
        verify(vehicles, never()).startTrip(any(), any(), any());
    }

    @Test
    void aBookingForLaterCannotStartATripYet() {
        // Testa: BR6, a viagem de uma reserva para mais tarde não começa antes da hora marcada.
        // Como: a reserva b1 começa daqui a 2 horas e ainda segura o veículo.
        // Espera: 409 e o veículo não muda.
        vehicle(VehicleState.RESERVED, "HUB-01");
        var start= NOW_MICROS.plus(Duration.ofHours(2));
        var later= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE, start,
                start.plus(Duration.ofMinutes(20)));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(later));

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT, "Your booking has not started yet.");
        verify(vehicles, never()).startTrip(any(), any(), any());
    }

    @Test
    void aTripStartsOnlyAtTheHubWhereTheVehicleIs() {
        // Testa: AC1, a viagem começa no hub do veículo.
        // Como: EB-001 está no HUB-01 e a Emma diz estar no HUB-02.
        // Espera: 409 a dizer onde está o veículo.
        vehicle(VehicleState.RESERVED, "HUB-01");

        refused(() -> service.start(EMMA, "HUB-02", null), HttpStatus.CONFLICT, "The vehicle is not at this hub. It is at HUB-01.");
    }

    @Test
    void aVehicleThatIsNoLongerReservedStartsNoTrip() {
        // Testa: o veículo entrou em manutenção depois da reserva.
        // Como: EB-001 MAINTENANCE.
        // Espera: 409 a pedir outra reserva.
        vehicle(VehicleState.MAINTENANCE, "HUB-01");

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT,
                "The vehicle can no longer be used. Book another vehicle.");
    }

    @Test
    void aUserWhoOwesMoneyCannotStartATrip() {
        // Testa: AC8 (BR8), enquanto não paga não começa outra viagem.
        // Como: a Emma tem uma charge por pagar.
        // Espera: 409.
        given(charges.hasOpenCharges("a1")).willReturn(true);

        refused(() -> service.start(EMMA, "HUB-01", null), HttpStatus.CONFLICT,
                "You have a charge to pay. Pay it before booking or starting a trip.");
    }

    @Test
    void currentReturnsTheTripInProgress() {
        // Testa: consultar a viagem em curso.
        // Como: a Emma está na viagem t1.
        // Espera: devolve t1.
        assertThat(service.current(EMMA)).contains(TRIP);
    }

    @Test
    void theVehiclePositionOfATripComesFromItsVehicle() {
        // Testa: a posição mostrada durante a viagem é a última posição do veículo da viagem.
        // Como: o porto de uso de veículos sabe a posição do EB-001.
        // Espera: devolve essa posição.
        given(vehicles.position("EB-001")).willReturn(Optional.of(new Location(41.5, -7.6)));

        assertThat(service.vehiclePosition(TRIP)).contains(new Location(41.5, -7.6));
    }

    @Test
    void endingTheTripParksTheVehicleChargesTheFareAndTellsThePayments() {
        // Testa: AC3, AC4 e AC7, terminar a viagem num hub com espaço.
        // Como: viagem de 30 min a 0.15 €/min; HUB-02 do mesmo cliente com 3 de 10 lugares ocupados.
        // Espera: viagem ENDED no HUB-02 com 4.50 €; veículo estacionado; charge TRIP PENDING a pagar em 30 min; evento TripEnded.
        var vehicle= vehicle(VehicleState.IN_USE, null);

        var ended= service.end(EMMA, "hub-02");

        assertThat(ended.status()).isEqualTo(TripStatus.ENDED);
        assertThat(ended.endHubCode()).isEqualTo("HUB-02");
        assertThat(ended.endedAt()).isEqualTo(NOW_MICROS);
        assertThat(ended.fare().billedMinutes()).isEqualTo(30);
        assertThat(ended.fare().finalAmount()).isEqualByComparingTo("4.50");
        verify(trips).end(ended);
        verify(vehicles).endTrip(vehicle, "HUB-02", EMMA, NOW_MICROS);
        verify(charges).add(new NewCharge("a1", ChargeKind.TRIP, "t1", null, new BigDecimal("4.50"), NOW_MICROS,
                NOW_MICROS.plus(Duration.ofMinutes(30))));
        verify(events).publishEvent(new TripEnded("t1", "a1", "ch1", new BigDecimal("4.50")));
    }

    @Test
    void overtimeIsChargedAtTheClientsRate() {
        // Testa: AC5, tempo além do máximo e da tolerância.
        // Como: viagem de 135 min; máximo 120 + 10; 0.15 €/min e 0.40 €/min extra.
        // Espera: 5 min extra; total 21.50 €.
        vehicle(VehicleState.IN_USE, null);
        var longTrip= new Trip("t1", "a1", "b1", "EB-001", "r1", UserProfile.TOURIST, "HUB-01", TripStatus.ACTIVE,
                NOW_MICROS.minus(Duration.ofMinutes(135)), null, null, null);
        given(trips.lockIfActive("t1")).willReturn(Optional.of(longTrip));

        var fare= service.end(EMMA, "HUB-02").fare();

        assertThat(fare.overtimeMinutes()).isEqualTo(5);
        assertThat(fare.overtimeAmount()).isEqualByComparingTo("2.00");
        assertThat(fare.finalAmount()).isEqualByComparingTo("21.50");
    }

    @Test
    void aFreeTripCreatesNoCharge() {
        // Testa: tarifa 0 (por exemplo, residentes de graça).
        // Como: o rule set tem 0 €/min para turistas em e-bike.
        // Espera: a viagem termina, não há charge e o evento leva chargeId nulo.
        vehicle(VehicleState.IN_USE, null);
        given(trips.tariff("r1", VehicleType.E_BIKE, UserProfile.TOURIST)).willReturn(Optional.of(BigDecimal.ZERO));

        service.end(EMMA, "HUB-02");

        verify(charges, never()).add(any());
        verify(events).publishEvent(new TripEnded("t1", "a1", null, new BigDecimal("0.00")));
    }

    @Test
    void withoutATripNothingEnds() {
        // Testa: terminar sem viagem em curso.
        // Como: a Emma não está numa viagem.
        // Espera: 409.
        given(trips.activeOf("a1")).willReturn(Optional.empty());

        refused(() -> service.end(EMMA, "HUB-02"), HttpStatus.CONFLICT, "You have no trip in progress.");
    }

    @Test
    void aTripEndedMeanwhileIsNotEndedTwice() {
        // Testa: dois pedidos para terminar a mesma viagem.
        // Como: t1 já não está ativa ao bloquear.
        // Espera: 409 e nada é cobrado.
        vehicle(VehicleState.AVAILABLE, "HUB-02");
        given(trips.lockIfActive("t1")).willReturn(Optional.empty());

        refused(() -> service.end(EMMA, "HUB-02"), HttpStatus.CONFLICT, "You have no trip in progress.");
        verify(charges, never()).add(any());
    }

    @Test
    void anUnknownHubIsNotFound() {
        // Testa: hub que não existe.
        // Como: nenhum hub NOPE.
        // Espera: 404.
        vehicle(VehicleState.IN_USE, null);
        given(vehicles.lockHub("NOPE")).willReturn(Optional.empty());

        refused(() -> service.end(EMMA, "NOPE"), HttpStatus.NOT_FOUND, "Hub not found.");
    }

    @Test
    void theTripEndsOnlyAtAHubOfTheSameClient() {
        // Testa: o veículo não muda de cliente no fim da viagem.
        // Como: HUB-09 pertence ao cliente c2.
        // Espera: 409.
        vehicle(VehicleState.IN_USE, null);
        given(vehicles.lockHub("HUB-09")).willReturn(Optional.of(new HubSlot("HUB-09", "c2", 10, 0)));

        refused(() -> service.end(EMMA, "HUB-09"), HttpStatus.CONFLICT,
                "End the trip at a hub of the client that owns the vehicle.");
    }

    @Test
    void aTripCannotEndAtAFullHub() {
        // Testa: AC3, só termina num hub com espaço livre.
        // Como: HUB-02 com 10 de 10 lugares ocupados.
        // Espera: 409 e a viagem continua.
        vehicle(VehicleState.IN_USE, null);
        given(vehicles.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 10, 10)));

        refused(() -> service.end(EMMA, "HUB-02"), HttpStatus.CONFLICT,
                "The hub has no free space. End the trip at another hub.");
        verify(trips, never()).end(any());
    }

    @Test
    void aMissingTariffIsAnError() {
        // Testa: rule set sem tarifa para o tipo e perfil (dados mal configurados).
        // Como: nenhuma tarifa para e-bike/turista.
        // Espera: erro interno, sem cobrar nada.
        vehicle(VehicleState.IN_USE, null);
        given(trips.tariff("r1", VehicleType.E_BIKE, UserProfile.TOURIST)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.end(EMMA, "HUB-02")).isInstanceOf(IllegalStateException.class);
        verify(charges, never()).add(any());
    }

    @Test
    void usersAreRemindedOnceBeforeTheMaximumDuration() {
        // Testa: AC6, aviso 10 min antes da duração máxima.
        // Como: t1 atinge o máximo daqui a 8 minutos.
        // Espera: notificação TRIP_ENDING com o veículo e os minutos; a viagem fica marcada como avisada.
        given(trips.toRemind(NOW.plus(Duration.ofMinutes(10))))
                .willReturn(List.of(new TripReminder("t1", "a1", "EB-001", NOW.plus(Duration.ofMinutes(8)))));

        assertThat(service.remindTripsNearTheirMaximum()).isEqualTo(1);

        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(TripService.REMINDER), message.capture(), eq(NOW));
        assertThat(message.getValue()).contains("EB-001", "8 minutos");
        verify(trips).markReminded("t1", NOW);
    }

    @Test
    void withoutTripsNearTheirMaximumNobodyIsReminded() {
        // Testa: nenhuma viagem perto do máximo.
        // Como: a lista está vazia.
        // Espera: nenhuma notificação.
        given(trips.toRemind(any())).willReturn(List.of());

        assertThat(service.remindTripsNearTheirMaximum()).isZero();
        verify(notifications, never()).add(anyString(), anyString(), anyString(), any());
    }
}

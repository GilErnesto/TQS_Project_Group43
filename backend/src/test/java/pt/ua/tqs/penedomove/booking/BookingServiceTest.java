package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeRepository;
import pt.ua.tqs.penedomove.payment.NewCharge;
import pt.ua.tqs.penedomove.payment.PaymentMethodService;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.ReservationAtRisk;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

class BookingServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-06T10:00:00.123456Z");
    private static final String EMMA= "emma@example.com";
    private static final Account ACCOUNT= new Account("a1", "Emma", EMMA, "hash", Role.USER, null, AccountStatus.ACTIVE);
    private static final RuleSet RULES= new RuleSet("r1", "c1", 120, new BigDecimal("0.40"), new BigDecimal("4.00"));

    private BookingRepository bookings;
    private ResidentService residents;
    private VehicleUse vehicles;
    private PaymentMethodService paymentMethods;
    private ChargeRepository charges;
    private NotificationRepository notifications;
    private ApplicationEventPublisher events;
    private BookingService service;

    @BeforeEach
    void setUp() {
        bookings= mock(BookingRepository.class);
        var accounts= mock(AccountRepository.class);
        residents= mock(ResidentService.class);
        vehicles= mock(VehicleUse.class);
        paymentMethods= mock(PaymentMethodService.class);
        charges= mock(ChargeRepository.class);
        notifications= mock(NotificationRepository.class);
        events= mock(ApplicationEventPublisher.class);
        service= new BookingService(bookings, accounts, residents, vehicles, paymentMethods, charges, notifications, events,
                Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(20), Duration.ofMinutes(30), Duration.ofHours(24), Duration.ofMinutes(15));
        given(accounts.findByEmail(EMMA)).willReturn(Optional.of(ACCOUNT));
        given(paymentMethods.hasValidPaymentMethod("a1")).willReturn(true);
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        given(bookings.currentRuleSet("c1")).willReturn(Optional.of(RULES));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(RULES));
        given(vehicles.minimumBattery()).willReturn(20);
        given(vehicles.permitted(any(), any())).willReturn(true);
    }

    private RegisteredVehicle vehicle(VehicleState state, int battery) {
        var vehicle= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", state, battery, NOW);
        given(vehicles.lock("EB-001")).willReturn(Optional.of(vehicle));
        return vehicle;
    }

    private static Booking booking(Instant holdUntil) {
        return new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE,
                holdUntil.minus(Duration.ofMinutes(20)), holdUntil);
    }

    private static void refused(Runnable action, HttpStatus status, String message) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BookingException.class)
                .hasMessage(message)
                .extracting(e -> ((BookingException) e).status())
                .isEqualTo(status);
    }

    @Test
    void bookingAnAvailableVehicleHoldsItFor20MinutesAndReservesIt() {
        // Testa: reservar um veículo disponível (US8.1).
        // Como: EB-001 AVAILABLE no HUB-01 com 80% de bateria; a Emma tem meio de pagamento e não tem reservas.
        // Espera: reserva ACTIVE de turista feita agora (em microssegundos), guardada até 20 min depois, com o rule set atual; o veículo fica reservado.
        var vehicle= vehicle(VehicleState.AVAILABLE, 80);

        var booking= service.book(EMMA, " EB-001 ", null);

        assertThat(booking.id()).isNotBlank();
        assertThat(booking.accountId()).isEqualTo("a1");
        assertThat(booking.vehicleCode()).isEqualTo("EB-001");
        assertThat(booking.hubCode()).isEqualTo("HUB-01");
        assertThat(booking.ruleSetId()).isEqualTo("r1");
        assertThat(booking.profile()).isEqualTo(UserProfile.TOURIST);
        assertThat(booking.status()).isEqualTo(BookingStatus.ACTIVE);
        assertThat(booking.startAt()).isEqualTo(NOW_MICROS);
        assertThat(booking.holdUntil()).isEqualTo(NOW_MICROS.plus(Duration.ofMinutes(20)));
        verify(vehicles).reserve(vehicle, EMMA, NOW_MICROS);
        verify(bookings).add(booking);
    }

    @Test
    void aVehicleCanBeBookedForLaterAndIsReservedAtOnce() {
        // Testa: AC1 da US8.3 (BR6), reserva antecipada.
        // Como: a Emma reserva EB-001 para daqui a 8 horas.
        // Espera: a reserva começa daí a 8 h e é guardada até 20 min depois disso; o veículo fica reservado já.
        var vehicle= vehicle(VehicleState.AVAILABLE, 80);
        var start= NOW_MICROS.plus(Duration.ofHours(8));

        var booking= service.book(EMMA, "EB-001", start);

        assertThat(booking.startAt()).isEqualTo(start);
        assertThat(booking.holdUntil()).isEqualTo(start.plus(Duration.ofMinutes(20)));
        verify(vehicles).reserve(vehicle, EMMA, NOW_MICROS);
    }

    @Test
    void aBookingCanStartExactly24HoursAhead() {
        // Testa: BR6, limite das 24 h aceite.
        // Como: início exatamente daqui a 24 h.
        // Espera: a reserva é feita.
        vehicle(VehicleState.AVAILABLE, 80);
        var start= NOW_MICROS.plus(Duration.ofHours(24));

        assertThat(service.book(EMMA, "EB-001", start).startAt()).isEqualTo(start);
    }

    @Test
    void aBookingCannotStartMoreThan24HoursAhead() {
        // Testa: BR6, 24 h e 1 min é recusado.
        // Como: início daqui a 24 h 01 min.
        // Espera: 400 e nada é reservado.
        vehicle(VehicleState.AVAILABLE, 80);

        refused(() -> service.book(EMMA, "EB-001", NOW_MICROS.plus(Duration.ofHours(24).plusMinutes(1))),
                HttpStatus.BAD_REQUEST, "A vehicle can be booked at most 24 hours in advance.");
        verify(vehicles, never()).reserve(any(), any(), any());
    }

    @Test
    void aBookingCannotStartInThePast() {
        // Testa: BR6, início no passado recusado.
        // Como: início há 1 minuto.
        // Espera: 400.
        refused(() -> service.book(EMMA, "EB-001", NOW_MICROS.minus(Duration.ofMinutes(1))),
                HttpStatus.BAD_REQUEST, "The start time cannot be in the past.");
    }

    @Test
    void cancellingAtLeast15MinutesBeforeTheStartIsFree() {
        // Testa: AC3 da US8.3 (BR5), 15:00 antes do início é grátis.
        // Como: a reserva b1 começa daqui a exatamente 15 minutos; a Emma cancela.
        // Espera: reserva CANCELLED, veículo libertado, taxa 0 e nenhuma charge.
        var start= NOW_MICROS.plus(Duration.ofMinutes(15));
        var booked= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE, start,
                start.plus(Duration.ofMinutes(20)));
        var vehicle= vehicle(VehicleState.RESERVED, 80);
        given(bookings.activeOf("a1")).willReturn(Optional.of(booked));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(booked));

        var cancellation= service.cancel(EMMA);

        assertThat(cancellation).isEqualTo(new Cancellation("b1", "EB-001", NOW_MICROS, BigDecimal.ZERO));
        verify(bookings).close("b1", BookingStatus.CANCELLED, NOW_MICROS);
        verify(vehicles).release(vehicle, NOW_MICROS);
        verify(charges, never()).add(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void cancellingLessThan15MinutesBeforeTheStartChargesTheNoShowFee() {
        // Testa: BR5, 14:59 antes do início é cobrado.
        // Como: a reserva b1 começa daqui a 14 min 59 s; a Emma cancela.
        // Espera: reserva CANCELLED, veículo libertado, charge NO_SHOW de 4.00 € e evento NoShowCharged.
        var start= NOW_MICROS.plus(Duration.ofMinutes(14).plusSeconds(59));
        var booked= new Booking("b1", "a1", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE, start,
                start.plus(Duration.ofMinutes(20)));
        var vehicle= vehicle(VehicleState.RESERVED, 80);
        given(bookings.activeOf("a1")).willReturn(Optional.of(booked));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(booked));
        given(charges.add(any())).willReturn("ch1");

        var cancellation= service.cancel(EMMA);

        assertThat(cancellation.fee()).isEqualByComparingTo("4.00");
        verify(bookings).close("b1", BookingStatus.CANCELLED, NOW_MICROS);
        verify(vehicles).release(vehicle, NOW_MICROS);
        verify(charges).add(new NewCharge("a1", ChargeKind.NO_SHOW, null, "b1", new BigDecimal("4.00"), NOW_MICROS,
                NOW_MICROS.plus(Duration.ofMinutes(30))));
        verify(events).publishEvent(new NoShowCharged("b1", "a1", "ch1", new BigDecimal("4.00")));
    }

    @Test
    void cancellingAnImmediateBookingChargesTheNoShowFee() {
        // Testa: BR5 numa reserva para agora, cujo início já passou.
        // Como: a reserva b1 começou há 5 minutos; a Emma cancela.
        // Espera: taxa de não comparência cobrada.
        var booked= booking(NOW_MICROS.plus(Duration.ofMinutes(15)));
        vehicle(VehicleState.RESERVED, 80);
        given(bookings.activeOf("a1")).willReturn(Optional.of(booked));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(booked));

        assertThat(service.cancel(EMMA).fee()).isEqualByComparingTo("4.00");
    }

    @Test
    void cancellingWithoutABookingIsNotFound() {
        // Testa: cancelar sem reserva ativa.
        // Como: a Emma não tem reserva.
        // Espera: 404.
        refused(() -> service.cancel(EMMA), HttpStatus.NOT_FOUND, "You have no active booking.");
    }

    @Test
    void aBookingThatEndedWhileCancellingIsNotFound() {
        // Testa: a reserva expirou ou a viagem começou entre a leitura e o bloqueio.
        // Como: b1 já não está ativa ao bloquear.
        // Espera: 404 e nada é cobrado.
        given(bookings.activeOf("a1")).willReturn(Optional.of(booking(NOW_MICROS.plus(Duration.ofMinutes(10)))));
        vehicle(VehicleState.RESERVED, 80);

        refused(() -> service.cancel(EMMA), HttpStatus.NOT_FOUND, "You have no active booking.");
        verify(charges, never()).add(any());
    }

    @Test
    void aLateCancellationWithAFreeNoShowChargesNothing() {
        // Testa: cliente com taxa de não comparência 0.
        // Como: cancelamento tardio com no_show_fee 0.
        // Espera: taxa 0, sem charge nem evento.
        var booked= booking(NOW_MICROS.plus(Duration.ofMinutes(15)));
        vehicle(VehicleState.RESERVED, 80);
        given(bookings.activeOf("a1")).willReturn(Optional.of(booked));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(booked));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(new RuleSet("r1", "c1", 120, BigDecimal.ONE, BigDecimal.ZERO)));

        assertThat(service.cancel(EMMA).fee()).isZero();
        verify(charges, never()).add(any());
    }

    @Test
    void anApprovedResidentBooksAsAResident() {
        // Testa: o perfil guardado na reserva de um residente aprovado.
        // Como: a Emma é residente aprovada do cliente c1, dono do veículo.
        // Espera: a reserva tem o perfil RESIDENT e a permissão é verificada para residentes.
        var vehicle= vehicle(VehicleState.AVAILABLE, 80);
        given(residents.isApprovedResident("a1", "c1")).willReturn(true);

        var booking= service.book(EMMA, "EB-001", null);

        assertThat(booking.profile()).isEqualTo(UserProfile.RESIDENT);
        verify(vehicles).permitted(vehicle, UserProfile.RESIDENT);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings= {"", "  "})
    void theVehicleCodeIsRequired(String code) {
        // Testa: pedido sem código de veículo.
        // Como: código nulo, vazio ou só com espaços.
        // Espera: 400 e nada é reservado.
        refused(() -> service.book(EMMA, code, null), HttpStatus.BAD_REQUEST, "The vehicle code is required.");
        verify(bookings, never()).add(any());
    }

    @Test
    void aUserWhoOwesMoneyCannotBook() {
        // Testa: BR8, quem tem um pagamento pendente não reserva.
        // Como: a Emma tem uma charge por pagar.
        // Espera: 409 com a mensagem do pagamento; o veículo nem é bloqueado.
        given(charges.hasOpenCharges("a1")).willReturn(true);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "You have a charge to pay. Pay it before booking or starting a trip.");
        verify(vehicles, never()).lock(anyString());
    }

    @Test
    void aUserWithoutAPaymentMethodCannotBook() {
        // Testa: a reserva só é confirmada com meio de pagamento válido (Epic 4).
        // Como: a Emma não tem meio de pagamento.
        // Espera: 409 a pedir um meio de pagamento.
        given(paymentMethods.hasValidPaymentMethod("a1")).willReturn(false);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT, "Add a payment method before booking a vehicle.");
        verify(bookings, never()).add(any());
    }

    @Test
    void aUserWithABookingCannotBookAgain() {
        // Testa: só uma reserva ou viagem ativa por utilizador.
        // Como: a Emma já tem uma reserva ativa.
        // Espera: 409 e nada é reservado.
        given(bookings.activeOf("a1")).willReturn(Optional.of(booking(NOW.plusSeconds(60))));

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT, "You already have an active booking or trip.");
        verify(vehicles, never()).lock(anyString());
    }

    @Test
    void aUserOnATripCannotBook() {
        // Testa: só uma reserva ou viagem ativa por utilizador.
        // Como: a Emma está numa viagem.
        // Espera: 409.
        given(bookings.hasActiveTrip("a1")).willReturn(true);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT, "You already have an active booking or trip.");
    }

    @Test
    void anUnknownVehicleIsNotFound() {
        // Testa: código de veículo que não existe.
        // Como: nenhum veículo EB-999.
        // Espera: 404.
        given(vehicles.lock("EB-999")).willReturn(Optional.empty());

        refused(() -> service.book(EMMA, "EB-999", null), HttpStatus.NOT_FOUND, "Vehicle not found.");
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= "AVAILABLE", mode= EnumSource.Mode.EXCLUDE)
    void onlyAnAvailableVehicleCanBeBooked(VehicleState state) {
        // Testa: só veículos disponíveis podem ser reservados; o segundo de dois pedidos simultâneos vê o veículo reservado.
        // Como: EB-001 em cada estado que não AVAILABLE.
        // Espera: 409 com a mensagem clara e o veículo não é alterado.
        vehicle(state, 80);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "The vehicle is not available. Someone else may have just booked it.");
        verify(vehicles, never()).reserve(any(), any(), any());
    }

    @Test
    void aVehicleOutsideAHubCannotBeBooked() {
        // Testa: só se reserva num hub.
        // Como: EB-001 AVAILABLE mas sem hub.
        // Espera: 409.
        given(vehicles.lock("EB-001")).willReturn(Optional.of(
                new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", null, VehicleState.AVAILABLE, 80, NOW)));

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "The vehicle is not available. Someone else may have just booked it.");
    }

    @Test
    void aVehicleBelowTheMinimumBatteryCannotBeBooked() {
        // Testa: bateria mínima para reservar.
        // Como: EB-001 AVAILABLE com 19%, mínimo 20%.
        // Espera: 409 sobre a bateria.
        vehicle(VehicleState.AVAILABLE, 19);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT, "The vehicle's battery is too low to book it.");
    }

    @Test
    void aVehicleAtTheMinimumBatteryCanBeBooked() {
        // Testa: o limite da bateria mínima.
        // Como: EB-001 AVAILABLE com exatamente 20%.
        // Espera: a reserva é feita.
        vehicle(VehicleState.AVAILABLE, 20);

        assertThat(service.book(EMMA, "EB-001", null).status()).isEqualTo(BookingStatus.ACTIVE);
    }

    @Test
    void aTypeTheProfileMayNotUseCannotBeBooked() {
        // Testa: US8.6, o perfil só reserva os tipos que o cliente permite.
        // Como: o cliente não deixa turistas usar e-bikes.
        // Espera: 409.
        var vehicle= vehicle(VehicleState.AVAILABLE, 80);
        given(vehicles.permitted(vehicle, UserProfile.TOURIST)).willReturn(false);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "Your profile cannot use this type of vehicle at this client.");
    }

    @Test
    void aClientWithoutRulesOfUseCannotBeBooked() {
        // Testa: cliente sem rule set em vigor.
        // Como: c1 não tem rule set atual.
        // Espera: 409.
        vehicle(VehicleState.AVAILABLE, 80);
        given(bookings.currentRuleSet("c1")).willReturn(Optional.empty());

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "The vehicle's client has not set its rules of use yet.");
    }

    @Test
    void aBookingStoredAtTheSameTimeAsAnotherOfTheUserIsRefused() {
        // Testa: dois pedidos simultâneos do mesmo utilizador.
        // Como: a base de dados recusa a segunda reserva ativa (índice único).
        // Espera: 409 em vez de erro 500.
        vehicle(VehicleState.AVAILABLE, 80);
        willThrow(new DuplicateKeyException("booking_active_account_idx")).given(bookings).add(any());

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT, "You already have an active booking or trip.");
    }

    @Test
    void aBookingStoredAtTheSameTimeAsAnotherForTheVehicleIsReportedAsUnavailable() {
        // Testa: dois pedidos simultâneos para o mesmo veículo, o segundo bate no índice de reserva ativa do veículo.
        // Como: a base de dados recusa a segunda reserva pelo índice booking_active_vehicle_idx.
        // Espera: 409 com a mensagem de veículo indisponível, não a de reserva própria.
        vehicle(VehicleState.AVAILABLE, 80);
        willThrow(new DuplicateKeyException("booking_active_vehicle_idx")).given(bookings).add(any());

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "The vehicle is not available. Someone else may have just booked it.");
    }

    @Test
    void currentReturnsTheActiveBooking() {
        // Testa: consultar a reserva ativa.
        // Como: a Emma tem a reserva b1.
        // Espera: devolve b1.
        var booking= booking(NOW.plusSeconds(60));
        given(bookings.activeOf("a1")).willReturn(Optional.of(booking));

        assertThat(service.current(EMMA)).contains(booking);
    }

    @Test
    void anEndedHoldExpiresTheBookingReleasesTheVehicleAndChargesTheNoShowFee() {
        // Testa: BR4, a reserva expira 20 min depois sem viagem.
        // Como: b1 guardada até agora; EB-001 RESERVED.
        // Espera: b1 EXPIRED, veículo libertado, charge NO_SHOW de 4.00 € a pagar em 30 min, evento NoShowCharged
        // para os pagamentos e notificação ao utilizador.
        var due= booking(NOW_MICROS);
        var vehicle= vehicle(VehicleState.RESERVED, 80);
        given(bookings.holdEndedBy(NOW_MICROS)).willReturn(List.of(due));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(due));
        given(charges.add(any())).willReturn("ch1");

        assertThat(service.expireEndedHolds()).isEqualTo(1);

        verify(bookings).close("b1", BookingStatus.EXPIRED, NOW_MICROS);
        verify(vehicles).release(vehicle, NOW_MICROS);
        var charge= ArgumentCaptor.forClass(NewCharge.class);
        verify(charges).add(charge.capture());
        assertThat(charge.getValue()).isEqualTo(new NewCharge("a1", ChargeKind.NO_SHOW, null, "b1",
                new BigDecimal("4.00"), NOW_MICROS, NOW_MICROS.plus(Duration.ofMinutes(30))));
        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(BookingService.NO_SHOW), message.capture(), eq(NOW_MICROS));
        assertThat(message.getValue()).contains("EB-001", "4.00 €");
        verify(events).publishEvent(new NoShowCharged("b1", "a1", "ch1", new BigDecimal("4.00")));
    }

    @Test
    void aBookingStartedSinceItWasReadDoesNotExpire() {
        // Testa: a expiração e o início da viagem ao mesmo tempo.
        // Como: b1 aparece na lista, mas já não está ativa quando é bloqueada.
        // Espera: nada muda e nada é cobrado.
        given(bookings.holdEndedBy(NOW_MICROS)).willReturn(List.of(booking(NOW_MICROS)));
        given(bookings.lockIfActive("b1")).willReturn(Optional.empty());
        vehicle(VehicleState.IN_USE, 80);

        assertThat(service.expireEndedHolds()).isZero();

        verify(bookings, never()).close(any(), any(), any());
        verify(charges, never()).add(any());
        verify(vehicles, never()).release(any(), any());
    }

    @Test
    void aVehicleWhoseHoldEndedCanBeBookedByAnotherUserAtOnce() {
        // Testa: BR4, o veículo de uma reserva cujo prazo acabou fica livre já, sem esperar pela verificação.
        // Como: a reserva b9 de outra conta (a2) para EB-001 terminou agora; a Emma reserva EB-001.
        // Espera: a reserva da outra conta fica EXPIRED e o veículo é libertado antes da nova reserva.
        var ended= new Booking("b9", "a2", "EB-001", "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE,
                NOW_MICROS.minus(Duration.ofMinutes(20)), NOW_MICROS);
        var reserved= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", VehicleState.RESERVED, 80, NOW);
        var available= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", VehicleState.AVAILABLE, 80, NOW);
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(ended));
        given(bookings.lockIfActive("b9")).willReturn(Optional.of(ended));
        given(vehicles.lock("EB-001")).willReturn(Optional.of(reserved), Optional.of(available));
        given(charges.add(any())).willReturn("ch1");

        var booking= service.book(EMMA, "EB-001", null);

        assertThat(booking.accountId()).isEqualTo("a1");
        verify(bookings).close("b9", BookingStatus.EXPIRED, NOW_MICROS);
        verify(vehicles).release(reserved, NOW_MICROS);
        verify(vehicles).reserve(available, EMMA, NOW_MICROS);
    }

    private static Booking held(String id, String accountId, String vehicleCode, Instant holdUntil) {
        return new Booking(id, accountId, vehicleCode, "HUB-01", "r1", UserProfile.TOURIST, BookingStatus.ACTIVE,
                holdUntil.minus(Duration.ofMinutes(20)), holdUntil);
    }

    private static RegisteredVehicle vehicle(String code, VehicleState state) {
        return new RegisteredVehicle(code, VehicleType.E_BIKE, "Bike", "c1", "HUB-01", state, 80, NOW);
    }

    /** Both vehicles have a hold of another user that has ended; EB-001 is free again once its hold expires. */
    private void endedHoldsOfOthersOnBothVehicles() {
        var requested= held("b9", "a2", "EB-001", NOW_MICROS);
        var unrelated= held("b8", "a3", "EB-002", NOW_MICROS);
        given(bookings.holdEndedBy(NOW_MICROS)).willReturn(List.of(unrelated, requested));
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(requested));
        given(bookings.activeForVehicle("EB-002")).willReturn(Optional.of(unrelated));
        given(bookings.lockIfActive("b9")).willReturn(Optional.of(requested));
        given(bookings.lockIfActive("b8")).willReturn(Optional.of(unrelated));
        given(vehicles.lock("EB-001")).willReturn(
                Optional.of(vehicle("EB-001", VehicleState.RESERVED)), Optional.of(vehicle("EB-001", VehicleState.AVAILABLE)));
        given(vehicles.lock("EB-002")).willReturn(Optional.of(vehicle("EB-002", VehicleState.RESERVED)));
        given(charges.add(any())).willReturn("ch1");
    }

    private void onlyTheRequestedVehiclesHoldExpired() {
        verify(bookings).close("b9", BookingStatus.EXPIRED, NOW_MICROS);
        verify(bookings, never()).close(eq("b8"), any(), any());
        verify(vehicles, never()).lock("EB-002");
        verify(notifications, never()).add(eq("a3"), any(), any(), any());
    }

    @Test
    void bookingAVehicleExpiresItsEndedHoldButNotTheOneOfAnotherVehicle() {
        // Testa: um pedido de reserva só trata a reserva acabada do veículo pedido; as outras são do scheduler.
        // Como: as reservas b9 (EB-001) e b8 (EB-002), de outras contas, terminaram; a Emma reserva EB-001.
        // Espera: b9 EXPIRED; b8 fica como está, o EB-002 não é bloqueado e o seu utilizador não é notificado.
        endedHoldsOfOthersOnBothVehicles();

        assertThat(service.book(EMMA, "EB-001", null).vehicleCode()).isEqualTo("EB-001");

        onlyTheRequestedVehiclesHoldExpired();
    }

    @Test
    void takingAVehicleForATripExpiresItsEndedHoldButNotTheOneOfAnotherVehicle() {
        // Testa: o mesmo no uso imediato (US8.3), que passa por eligible, com o código escrito em minúsculas.
        // Como: b9 (EB-001) e b8 (EB-002), de outras contas, terminaram; a Emma quer usar já " eb-001 ".
        // Espera: pode usar o EB-001; b9 EXPIRED e b8 fica como está.
        endedHoldsOfOthersOnBothVehicles();

        assertThat(service.eligible(EMMA, " eb-001 ").vehicle().state()).isEqualTo(VehicleState.AVAILABLE);

        onlyTheRequestedVehiclesHoldExpired();
    }

    @Test
    void aHoldThatHasNotEndedIsNotTouchedByAnotherUsersRequest() {
        // Testa: só uma reserva cujo prazo acabou é expirada pelo pedido.
        // Como: a reserva b9 de outra conta para EB-001 acaba daqui a 1 segundo; a Emma tenta reservá-lo.
        // Espera: recusado por não estar disponível; b9 nem é bloqueada.
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(held("b9", "a2", "EB-001", NOW_MICROS.plusSeconds(1))));
        vehicle(VehicleState.RESERVED, 80);

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "The vehicle is not available. Someone else may have just booked it.");

        verify(bookings, never()).lockIfActive(any());
        verify(bookings, never()).close(any(), any(), any());
    }

    @Test
    void theUsersOwnEndedHoldOnAnotherVehicleExpiresAndItsFeeMustBePaidFirst() {
        // Testa: BR8, quem deixou acabar a sua reserva é logo informado da taxa por pagar, sem esperar pelo scheduler.
        // Como: a reserva b1 da Emma para EB-002 terminou; ela reserva EB-001, que está disponível.
        // Espera: b1 EXPIRED com taxa, e o pedido é recusado por haver uma cobrança por pagar.
        var own= held("b1", "a1", "EB-002", NOW_MICROS);
        var owes= new AtomicBoolean();
        given(bookings.activeOf("a1")).willReturn(Optional.of(own));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(own));
        given(vehicles.lock("EB-002")).willReturn(Optional.of(vehicle("EB-002", VehicleState.RESERVED)));
        vehicle(VehicleState.AVAILABLE, 80);
        given(charges.add(any())).willAnswer(call -> {
            owes.set(true);
            return "ch1";
        });
        given(charges.hasOpenCharges("a1")).willAnswer(call -> owes.get());

        refused(() -> service.book(EMMA, "EB-001", null), HttpStatus.CONFLICT,
                "You have a charge to pay. Pay it before booking or starting a trip.");

        verify(bookings).close("b1", BookingStatus.EXPIRED, NOW_MICROS);
    }

    @Test
    void theUsersOwnEndedHoldOnTheRequestedVehicleExpiresOnlyOnce() {
        // Testa: a reserva do veículo pedido e a do próprio utilizador podem ser a mesma.
        // Como: a reserva b1 da Emma para EB-001 terminou, com taxa 0; ela volta a reservar EB-001.
        // Espera: b1 é bloqueada e fechada uma só vez, com uma só notificação, e a nova reserva é feita.
        var own= held("b1", "a1", "EB-001", NOW_MICROS);
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(own));
        given(bookings.activeOf("a1")).willReturn(Optional.of(own), Optional.empty());
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(own));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(new RuleSet("r1", "c1", 120, BigDecimal.ONE, BigDecimal.ZERO)));
        given(vehicles.lock("EB-001")).willReturn(
                Optional.of(vehicle("EB-001", VehicleState.RESERVED)), Optional.of(vehicle("EB-001", VehicleState.AVAILABLE)));

        assertThat(service.book(EMMA, "EB-001", null).vehicleCode()).isEqualTo("EB-001");

        verify(bookings, times(1)).lockIfActive("b1");
        verify(bookings, times(1)).close("b1", BookingStatus.EXPIRED, NOW_MICROS);
        verify(notifications, times(1)).add(eq("a1"), eq(BookingService.NO_SHOW), anyString(), eq(NOW_MICROS));
    }

    @ParameterizedTest
    @ValueSource(booleans= {true, false})
    void twoEndedHoldsAreLockedInTheOrderOfTheScheduledCheck(boolean ownEndedFirst) {
        // Testa: dois pedidos cruzados (cada um quer o veículo da reserva acabada do outro) não ficam em deadlock.
        // Como: terminaram a reserva b1 da Emma (EB-002) e a b9 de outra conta (EB-001), uma 1 minuto antes da outra;
        // taxa 0; a Emma reserva EB-001.
        // Espera: os veículos são bloqueados pela ordem do fim das reservas, a mesma do holdEndedBy, e cada um antes da sua reserva.
        var earlier= NOW_MICROS.minus(Duration.ofMinutes(1));
        var own= held("b1", "a1", "EB-002", ownEndedFirst ? earlier : NOW_MICROS);
        var requested= held("b9", "a2", "EB-001", ownEndedFirst ? NOW_MICROS : earlier);
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(requested));
        given(bookings.activeOf("a1")).willReturn(Optional.of(own), Optional.empty());
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(own));
        given(bookings.lockIfActive("b9")).willReturn(Optional.of(requested));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(new RuleSet("r1", "c1", 120, BigDecimal.ONE, BigDecimal.ZERO)));
        given(vehicles.lock("EB-001")).willReturn(
                Optional.of(vehicle("EB-001", VehicleState.RESERVED)), Optional.of(vehicle("EB-001", VehicleState.AVAILABLE)));
        given(vehicles.lock("EB-002")).willReturn(Optional.of(vehicle("EB-002", VehicleState.RESERVED)));

        service.book(EMMA, "EB-001", null);

        var first= ownEndedFirst ? own : requested;
        var second= ownEndedFirst ? requested : own;
        var locks= inOrder(vehicles, bookings);
        locks.verify(vehicles).lock(first.vehicleCode());
        locks.verify(bookings).lockIfActive(first.id());
        locks.verify(vehicles).lock(second.vehicleCode());
        locks.verify(bookings).lockIfActive(second.id());
    }

    @Test
    void aFreeNoShowIsNotCharged() {
        // Testa: cliente com taxa de não comparência 0.
        // Como: rule set com no_show_fee 0.
        // Espera: a reserva expira e o utilizador é avisado, mas nenhuma charge é criada nem há evento para os pagamentos.
        var due= booking(NOW_MICROS);
        vehicle(VehicleState.RESERVED, 80);
        given(bookings.holdEndedBy(NOW_MICROS)).willReturn(List.of(due));
        given(bookings.lockIfActive("b1")).willReturn(Optional.of(due));
        given(bookings.ruleSet("r1")).willReturn(Optional.of(new RuleSet("r1", "c1", 120, BigDecimal.ONE, BigDecimal.ZERO)));

        assertThat(service.expireEndedHolds()).isEqualTo(1);

        verify(charges, never()).add(any());
        verify(events, never()).publishEvent(any(Object.class));
        verify(notifications).add(eq("a1"), eq(BookingService.NO_SHOW), anyString(), eq(NOW_MICROS));
    }

    @Test
    void aVehicleGoingIntoMaintenanceCancelsItsBookingWithoutAFee() {
        // Testa: ReservationAtRisk, o veículo reservado entra em manutenção (avaria ou ticket).
        // Como: b1 ativa para EB-001.
        // Espera: b1 CANCELLED, utilizador notificado, nenhuma charge.
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.of(booking(NOW.plusSeconds(600))));

        service.on(new ReservationAtRisk("EB-001"));

        verify(bookings).close("b1", BookingStatus.CANCELLED, NOW);
        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(BookingService.CANCELLED), message.capture(), eq(NOW));
        assertThat(message.getValue()).contains("EB-001", "deixou de estar disponível");
        verify(charges, never()).add(any());
    }

    @Test
    void aVehicleWithoutABookingIsIgnored() {
        // Testa: ReservationAtRisk sem reserva ativa.
        // Como: EB-001 não tem reserva ativa.
        // Espera: nada muda.
        given(bookings.activeForVehicle("EB-001")).willReturn(Optional.empty());

        service.on(new ReservationAtRisk("EB-001"));

        verify(bookings, never()).close(any(), any(), any());
        verify(notifications, never()).add(any(), any(), any(), any());
    }
}

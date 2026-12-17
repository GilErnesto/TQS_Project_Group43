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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.payment.ChargeRepository;
import pt.ua.tqs.penedomove.payment.PaymentMethodService;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

class RecurringBookingServiceTest {

    // Monday 7 December 2026, 07:30 in Lisbon (UTC+0 in winter)
    private static final Instant NOW= Instant.parse("2026-12-07T07:30:00Z");
    private static final Instant TOMORROW= Instant.parse("2026-12-08T07:30:00Z");
    private static final String MARTA= "marta@example.com";
    private static final Account ACCOUNT= new Account("a1", "Marta", MARTA, "hash", Role.USER, null, AccountStatus.ACTIVE);
    private static final Set<DayOfWeek> WEEKDAYS= EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);
    private static final WeeklySchedule AT_0730= WeeklySchedule.of(WEEKDAYS, LocalTime.of(7, 30));
    private static final RuleSet RULES= new RuleSet("r1", "c1", 120, BigDecimal.ONE, new BigDecimal("4.00"));

    private RecurringBookingRepository recurring;
    private BookingRepository bookings;
    private BookingService bookingRules;
    private PaymentMethodService paymentMethods;
    private ChargeRepository charges;
    private VehicleUse vehicles;
    private NotificationRepository notifications;
    private RecurringBookingService service;

    @BeforeEach
    void setUp() {
        recurring= mock(RecurringBookingRepository.class);
        bookings= mock(BookingRepository.class);
        bookingRules= mock(BookingService.class);
        var accounts= mock(AccountRepository.class);
        paymentMethods= mock(PaymentMethodService.class);
        charges= mock(ChargeRepository.class);
        vehicles= mock(VehicleUse.class);
        notifications= mock(NotificationRepository.class);
        service= new RecurringBookingService(recurring, bookings, bookingRules, accounts, paymentMethods, charges, vehicles,
                notifications, new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofHours(24));
        given(bookingRules.accountOf(MARTA)).willReturn(ACCOUNT);
        given(accounts.findById("a1")).willReturn(Optional.of(ACCOUNT));
        given(paymentMethods.hasValidPaymentMethod("a1")).willReturn(true);
        given(bookings.activeOf("a1")).willReturn(Optional.empty());
        given(bookings.currentRuleSet("c1")).willReturn(Optional.of(RULES));
        given(vehicles.minimumBattery()).willReturn(20);
        given(vehicles.permitted(any(), any())).willReturn(true);
        given(bookingRules.profileFor(any(), any())).willReturn(UserProfile.RESIDENT);
        given(recurring.activeIds()).willReturn(List.of("rb1"));
    }

    private static RecurringBooking recurringBooking(VehicleType type, Instant handledUntil) {
        return new RecurringBooking("rb1", "a1", MARTA, "HUB-01", type, AT_0730, RecurringStatus.ACTIVE, handledUntil);
    }

    private RegisteredVehicle vehicle(String code, VehicleType type, VehicleState state) {
        var vehicle= new RegisteredVehicle(code, type, "Model", "c1", "HUB-01", state, 90, NOW);
        given(vehicles.lock(code)).willReturn(Optional.of(vehicle));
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
    void aRecurringBookingIsSetUpWithTheUsersConsent() {
        // Testa: AC1 da US8.4, a utilizadora escolhe dias, hora e hub e consente.
        // Como: dias úteis às 07:30:45 no "hub-01", só e-bikes, com consentimento.
        // Espera: guardada com a hora ao minuto, no hub em maiúsculas, com o consentimento dado agora.
        var created= recurringBooking(VehicleType.E_BIKE, NOW);
        given(recurring.add("a1", "HUB-01", VehicleType.E_BIKE, AT_0730, NOW)).willReturn(Optional.of(created));

        assertThat(service.create(MARTA, " hub-01 ", VehicleType.E_BIKE, WEEKDAYS, LocalTime.of(7, 30, 45), true))
                .isEqualTo(created);
    }

    @Test
    void withoutConsentNothingIsSetUp() {
        // Testa: AC1, o consentimento é obrigatório.
        // Como: o pedido não confirma o consentimento.
        // Espera: 400 e nada guardado.
        refused(() -> service.create(MARTA, "HUB-01", null, WEEKDAYS, LocalTime.of(7, 30), false), HttpStatus.BAD_REQUEST,
                "Confirm that bookings will be made on your behalf.");
        verify(recurring, never()).add(any(), any(), any(), any(), any());
    }

    @Test
    void aRecurringBookingNeedsAHubDaysAndATime() {
        // Testa: os campos obrigatórios.
        // Como: sem hub, sem dias, sem hora; e um hub que não existe.
        // Espera: 400 com a mensagem de cada um e 404 para o hub.
        refused(() -> service.create(MARTA, " ", null, WEEKDAYS, LocalTime.NOON, true), HttpStatus.BAD_REQUEST,
                "The hub code is required.");
        refused(() -> service.create(MARTA, "HUB-01", null, Set.of(), LocalTime.NOON, true), HttpStatus.BAD_REQUEST,
                "Choose at least one day of the week.");
        refused(() -> service.create(MARTA, "HUB-01", null, null, LocalTime.NOON, true), HttpStatus.BAD_REQUEST,
                "Choose at least one day of the week.");
        refused(() -> service.create(MARTA, "HUB-01", null, WEEKDAYS, null, true), HttpStatus.BAD_REQUEST,
                "The time is required.");
        given(recurring.add(any(), any(), any(), any(), any())).willReturn(Optional.empty());
        refused(() -> service.create(MARTA, "NOPE", null, WEEKDAYS, LocalTime.NOON, true), HttpStatus.NOT_FOUND,
                "Hub not found.");
    }

    @Test
    void theBookingIsMade24HoursBeforeItsStartWithTheFullestVehicle() {
        // Testa: AC2 da US8.4 (BR17), segunda às 07:30 é feita a reserva de terça às 07:30.
        // Como: tratada até agora; EB-001 (mais bateria) e EB-002 disponíveis no HUB-01.
        // Espera: reserva de EB-001 para terça 07:30, ligada à recorrente, ocorrência tratada e a Marta avisada.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, NOW)));
        given(recurring.availableAt("HUB-01", null, 20)).willReturn(List.of("EB-001", "EB-002"));
        vehicle("EB-001", VehicleType.E_BIKE, VehicleState.AVAILABLE);
        given(bookingRules.book(MARTA, "EB-001", TOMORROW)).willReturn(new Booking("b9", "a1", "EB-001", "HUB-01", "r1",
                UserProfile.RESIDENT, BookingStatus.ACTIVE, TOMORROW, TOMORROW.plus(Duration.ofMinutes(20))));

        assertThat(service.createDueBookings()).isEqualTo(1);

        verify(recurring).link("b9", "rb1");
        verify(recurring).handledUntil("rb1", TOMORROW);
        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(RecurringBookingService.BOOKED), message.capture(), eq(NOW));
        assertThat(message.getValue()).contains("EB-001", "HUB-01", "08/12 às 07:30");
        verify(bookingRules, never()).book(MARTA, "EB-002", TOMORROW);
    }

    @Test
    void aRecurringBookingThatFailsDoesNotStopTheOthers() {
        // Testa: uma reserva recorrente que falha não impede as seguintes de serem tratadas.
        // Como: a leitura da reserva rb1 falha; a rb2 é uma reserva normal para terça às 07:30.
        // Espera: só a rb2 conta como feita e fica tratada até terça.
        given(recurring.activeIds()).willReturn(List.of("rb1", "rb2"));
        willThrow(new IllegalStateException("database unavailable")).given(recurring).lockIfActive("rb1");
        var second= new RecurringBooking("rb2", "a1", MARTA, "HUB-01", null, AT_0730, RecurringStatus.ACTIVE, NOW);
        given(recurring.lockIfActive("rb2")).willReturn(Optional.of(second));
        given(recurring.availableAt("HUB-01", null, 20)).willReturn(List.of("EB-001"));
        vehicle("EB-001", VehicleType.E_BIKE, VehicleState.AVAILABLE);
        given(bookingRules.book(MARTA, "EB-001", TOMORROW)).willReturn(new Booking("b9", "a1", "EB-001", "HUB-01", "r1",
                UserProfile.RESIDENT, BookingStatus.ACTIVE, TOMORROW, TOMORROW.plus(Duration.ofMinutes(20))));

        assertThat(service.createDueBookings()).isEqualTo(1);

        verify(recurring).handledUntil("rb2", TOMORROW);
    }

    @Test
    void nothingIsMadeMoreThan24HoursAhead() {
        // Testa: BR17, só 24 h antes.
        // Como: já tratada até terça 07:30; a seguinte (quarta) começa daqui a 48 h.
        // Espera: nenhuma reserva nem aviso.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, TOMORROW)));

        assertThat(service.createDueBookings()).isZero();

        verify(bookingRules, never()).book(any(), any(), any());
        verify(notifications, never()).add(any(), any(), any(), any());
    }

    @Test
    void whileTheUserHasAnotherBookingOrTripItIsTriedAgainLater() {
        // Testa: BR7 com BR17, a Marta está na viagem de segunda quando chega a hora de reservar terça.
        // Como: tem uma viagem ativa.
        // Espera: nada é feito nem avisado, e a ocorrência fica por tratar para a próxima verificação.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, NOW)));
        given(bookings.hasActiveTrip("a1")).willReturn(true);

        assertThat(service.createDueBookings()).isZero();

        verify(recurring, never()).handledUntil(any(), any());
        verify(notifications, never()).add(any(), any(), any(), any());
    }

    @Test
    void anOccurrenceWhoseStartPassedIsSkippedAndTheUserTold() {
        // Testa: a ocorrência não pôde ser feita até à hora de início.
        // Como: tratada até domingo; a de segunda 07:30 começou agora (não está no futuro).
        // Espera: segunda é saltada com aviso; terça, que já está nas 24 h, também é tentada.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, Instant.parse("2026-12-06T12:00:00Z"))));
        given(recurring.availableAt("HUB-01", null, 20)).willReturn(List.of());

        service.createDueBookings();

        verify(recurring).handledUntil("rb1", NOW);
        verify(recurring).handledUntil("rb1", TOMORROW);
        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications, times(2)).add(eq("a1"), eq(RecurringBookingService.SKIPPED), message.capture(), eq(NOW));
        assertThat(message.getAllValues().get(0)).contains("07/12 às 07:30", "outra reserva ou viagem");
        assertThat(message.getAllValues().get(1)).contains("08/12 às 07:30", "nenhum veículo disponível");
    }

    @Test
    void withoutAnAvailableVehicleNoBookingIsMadeAndTheUserIsTold() {
        // Testa: AC4 da US8.4 (BR17), sem veículo disponível.
        // Como: não há veículos disponíveis do tipo pedido no HUB-01.
        // Espera: nenhuma reserva, ocorrência tratada e aviso à Marta.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(VehicleType.E_SCOOTER, NOW)));
        given(recurring.availableAt("HUB-01", VehicleType.E_SCOOTER, 20)).willReturn(List.of());

        assertThat(service.createDueBookings()).isZero();

        verify(recurring).handledUntil("rb1", TOMORROW);
        verify(notifications).add(eq("a1"), eq(RecurringBookingService.SKIPPED), anyString(), eq(NOW));
        verify(bookingRules, never()).book(any(), any(), any());
    }

    @Test
    void aVehicleTheUserMayNotUseIsPassedOver() {
        // Testa: AC3 da US8.4, as regras de uma reserva manual (perfil e estado).
        // Como: EB-001 já não está disponível; EB-002 não é permitido ao perfil; EB-003 serve.
        // Espera: reserva de EB-003.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, NOW)));
        given(recurring.availableAt("HUB-01", null, 20)).willReturn(List.of("EB-001", "EB-002", "EB-003"));
        vehicle("EB-001", VehicleType.E_BIKE, VehicleState.RESERVED);
        var notAllowed= vehicle("EB-002", VehicleType.E_SCOOTER, VehicleState.AVAILABLE);
        vehicle("EB-003", VehicleType.E_BIKE, VehicleState.AVAILABLE);
        given(vehicles.permitted(notAllowed, UserProfile.RESIDENT)).willReturn(false);
        given(bookingRules.book(MARTA, "EB-003", TOMORROW)).willReturn(new Booking("b9", "a1", "EB-003", "HUB-01", "r1",
                UserProfile.RESIDENT, BookingStatus.ACTIVE, TOMORROW, TOMORROW.plus(Duration.ofMinutes(20))));

        assertThat(service.createDueBookings()).isEqualTo(1);

        verify(bookingRules).book(MARTA, "EB-003", TOMORROW);
    }

    @Test
    void aUserWhoOwesMoneyGetsNoBooking() {
        // Testa: BR8, quem deve dinheiro não reserva, nem por recorrência.
        // Como: a Marta tem uma charge por pagar.
        // Espera: ocorrência saltada com aviso.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, NOW)));
        given(charges.hasOpenCharges("a1")).willReturn(true);

        service.createDueBookings();

        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(RecurringBookingService.SKIPPED), message.capture(), eq(NOW));
        assertThat(message.getValue()).contains("pagamento em falta");
        verify(recurring).handledUntil("rb1", TOMORROW);
    }

    @Test
    void aUserWithoutAPaymentMethodGetsNoBooking() {
        // Testa: AC3, a reserva recorrente precisa de um meio de pagamento, como a manual.
        // Como: a Marta já não tem meio de pagamento válido.
        // Espera: ocorrência saltada com aviso.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.of(recurringBooking(null, NOW)));
        given(paymentMethods.hasValidPaymentMethod("a1")).willReturn(false);

        service.createDueBookings();

        var message= ArgumentCaptor.forClass(String.class);
        verify(notifications).add(eq("a1"), eq(RecurringBookingService.SKIPPED), message.capture(), eq(NOW));
        assertThat(message.getValue()).contains("meio de pagamento");
    }

    @Test
    void aRecurringBookingHeldByAnotherRunIsLeftAlone() {
        // Testa: duas verificações ao mesmo tempo.
        // Como: a recorrente está bloqueada por outra verificação.
        // Espera: nada.
        given(recurring.lockIfActive("rb1")).willReturn(Optional.empty());

        assertThat(service.createDueBookings()).isZero();

        verify(notifications, never()).add(any(), any(), any(), any());
    }

    @Test
    void pausingAndResumingChangeTheStatus() {
        // Testa: AC4, pausar e retomar.
        // Como: a Marta pausa rb1 e depois retoma-a.
        // Espera: PAUSED; ao retomar ACTIVE, contando só a partir de agora.
        var active= recurringBooking(null, NOW);
        var paused= new RecurringBooking("rb1", "a1", MARTA, "HUB-01", null, AT_0730, RecurringStatus.PAUSED, NOW);
        given(recurring.find("rb1", "a1")).willReturn(Optional.of(active), Optional.of(paused), Optional.of(paused),
                Optional.of(active));

        assertThat(service.pause(MARTA, "rb1").status()).isEqualTo(RecurringStatus.PAUSED);
        verify(recurring).setStatus("rb1", RecurringStatus.PAUSED, null);
        assertThat(service.resume(MARTA, "rb1").status()).isEqualTo(RecurringStatus.ACTIVE);
        verify(recurring).setStatus("rb1", RecurringStatus.ACTIVE, NOW);
    }

    @Test
    void resumingAnActiveRecurringBookingChangesNothing() {
        // Testa: retomar uma recorrente que não está em pausa.
        // Como: rb1 está ativa.
        // Espera: o estado não é mexido.
        given(recurring.find("rb1", "a1")).willReturn(Optional.of(recurringBooking(null, NOW)));

        service.resume(MARTA, "rb1");

        verify(recurring, never()).setStatus(any(), any(), any());
    }

    @Test
    void deletingStopsIt() {
        // Testa: AC4, apagar.
        // Como: a Marta apaga rb1.
        // Espera: DELETED.
        given(recurring.find("rb1", "a1")).willReturn(Optional.of(recurringBooking(null, NOW)));

        service.delete(MARTA, "rb1");

        verify(recurring).setStatus("rb1", RecurringStatus.DELETED, null);
    }

    @Test
    void someoneElsesRecurringBookingIsNotFound() {
        // Testa: cada utilizador só mexe nas suas.
        // Como: rb2 não é da Marta.
        // Espera: 404.
        given(recurring.find("rb2", "a1")).willReturn(Optional.empty());

        refused(() -> service.pause(MARTA, "rb2"), HttpStatus.NOT_FOUND, "Recurring booking not found.");
        refused(() -> service.delete(MARTA, "rb2"), HttpStatus.NOT_FOUND, "Recurring booking not found.");
    }

    @Test
    void theNextStartIsShownOnlyWhileActive() {
        // Testa: a próxima reserva mostrada à utilizadora.
        // Como: ativa e tratada até agora; ativa e tratada até terça; em pausa.
        // Espera: terça; quarta; nenhuma.
        assertThat(service.nextStart(recurringBooking(null, NOW))).isEqualTo(TOMORROW);
        assertThat(service.nextStart(recurringBooking(null, TOMORROW))).isEqualTo(Instant.parse("2026-12-09T07:30:00Z"));
        assertThat(service.nextStart(new RecurringBooking("rb1", "a1", MARTA, "HUB-01", null, AT_0730,
                RecurringStatus.PAUSED, NOW))).isNull();
    }

    @Test
    void theListShowsTheUsersRecurringBookings() {
        // Testa: listar as recorrentes da utilizadora.
        // Como: a Marta tem rb1.
        // Espera: a lista com rb1.
        given(recurring.listOf("a1")).willReturn(List.of(recurringBooking(null, NOW)));

        assertThat(service.listOf(MARTA)).extracting(RecurringBooking::id).containsExactly("rb1");
    }
}

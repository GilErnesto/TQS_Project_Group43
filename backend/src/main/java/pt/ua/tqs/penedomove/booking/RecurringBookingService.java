package pt.ua.tqs.penedomove.booking;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.payment.ChargeRepository;
import pt.ua.tqs.penedomove.payment.PaymentMethodService;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

/**
 * Recurring bookings of US8.4. The user chooses the days, the time and the hub, and optionally the type of vehicle, and
 * consents to bookings being made on their behalf. Each occurrence becomes a normal booking 24 hours before its start
 * (BR17), following the same rules as a manual one, with the available vehicle with the most battery.
 *
 * <p>A user can have one active booking or trip at a time (BR7). When that blocks an occurrence, it is tried again at
 * each run until the user is free, and skipped only if its start comes first. An occurrence is also skipped, and the
 * user told, when they owe money or have no payment method, or when no vehicle is available.
 */
@Service
public class RecurringBookingService {

    static final String BOOKED= "RECURRING_BOOKED";
    static final String SKIPPED= "RECURRING_SKIPPED";
    private static final Logger LOG= LoggerFactory.getLogger(RecurringBookingService.class);
    private static final DateTimeFormatter WHEN= DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm", Locale.forLanguageTag("pt-PT"));

    private final RecurringBookingRepository recurring;
    private final BookingRepository bookings;
    private final BookingService bookingRules;
    private final AccountRepository accounts;
    private final PaymentMethodService paymentMethods;
    private final ChargeRepository charges;
    private final VehicleUse vehicles;
    private final NotificationRepository notifications;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final Duration ahead;

    RecurringBookingService(
            RecurringBookingRepository recurring,
            BookingRepository bookings,
            BookingService bookingRules,
            AccountRepository accounts,
            PaymentMethodService paymentMethods,
            ChargeRepository charges,
            VehicleUse vehicles,
            NotificationRepository notifications,
            TransactionTemplate transactions,
            Clock clock,
            @Value("${penedomove.booking.max-advance:24h}") Duration ahead) {
        this.recurring= recurring;
        this.bookings= bookings;
        this.bookingRules= bookingRules;
        this.accounts= accounts;
        this.paymentMethods= paymentMethods;
        this.charges= charges;
        this.vehicles= vehicles;
        this.notifications= notifications;
        this.transactions= transactions;
        this.clock= clock;
        this.ahead= ahead;
    }

    /** Sets up a recurring booking; the user must confirm that bookings will be made on their behalf. */
    @Transactional
    public RecurringBooking create(String email, String hubCode, VehicleType vehicleType, Set<DayOfWeek> days,
            LocalTime time, boolean consent) {
        if (!consent) {
            throw BookingException.invalid("Confirm that bookings will be made on your behalf.");
        }
        if (hubCode == null || hubCode.isBlank()) {
            throw BookingException.invalid("The hub code is required.");
        }
        if (days == null || days.isEmpty()) {
            throw BookingException.invalid("Choose at least one day of the week.");
        }
        if (time == null) {
            throw BookingException.invalid("The time is required.");
        }
        var schedule= WeeklySchedule.of(days, time.truncatedTo(ChronoUnit.MINUTES));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        return recurring.add(accountOf(email).id(), hubCode.strip().toUpperCase(Locale.ROOT), vehicleType, schedule, now)
                .orElseThrow(() -> BookingException.notFound("Hub not found."));
    }

    @Transactional(readOnly= true)
    public List<RecurringBooking> listOf(String email) {
        return recurring.listOf(accountOf(email).id());
    }

    /** No more bookings are made until it is resumed; a booking already made is kept. */
    @Transactional
    public RecurringBooking pause(String email, String id) {
        var found= own(email, id);
        recurring.setStatus(found.id(), RecurringStatus.PAUSED, null);
        return own(email, id);
    }

    /** Bookings are made again, from the next start after now: the ones missed while paused are not. */
    @Transactional
    public RecurringBooking resume(String email, String id) {
        var found= own(email, id);
        if (found.status() == RecurringStatus.PAUSED) {
            recurring.setStatus(found.id(), RecurringStatus.ACTIVE, clock.instant().truncatedTo(ChronoUnit.MICROS));
        }
        return own(email, id);
    }

    /** No more bookings are made; a booking already made is kept, and the user can cancel it. */
    @Transactional
    public void delete(String email, String id) {
        recurring.setStatus(own(email, id).id(), RecurringStatus.DELETED, null);
    }

    /** When the next booking is made from now on, or null if the recurring booking is paused. */
    public Instant nextStart(RecurringBooking booking) {
        if (booking.status() != RecurringStatus.ACTIVE) {
            return null;
        }
        var now= clock.instant();
        var after= booking.handledUntil().isAfter(now) ? booking.handledUntil() : now;
        return booking.schedule().nextAfter(after);
    }

    /**
     * Makes the bookings whose start is now within 24 hours, each recurring booking in its own transaction so that a
     * failure in one does not stop the others. Run by {@link BookingScheduler}.
     *
     * @return how many bookings were made
     */
    public int createDueBookings() {
        var made= 0;
        for (var id : recurring.activeIds()) {
            try {
                made+= Objects.requireNonNullElse(transactions.execute(status -> createDueBookings(id)), 0);
            } catch (RuntimeException e) {
                LOG.warn("Recurring booking {} failed", id, e);
            }
        }
        return made;
    }

    private int createDueBookings(String id) {
        var locked= recurring.lockIfActive(id);
        if (locked.isEmpty()) {
            return 0;
        }
        var booking= locked.get();
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var made= 0;
        var after= booking.handledUntil();
        while (true) {
            var start= booking.schedule().nextAfter(after);
            if (start.minus(ahead).isAfter(now)) {
                break;
            }
            var outcome= start.isAfter(now)
                    ? book(booking, start, now)
                    : skip(booking, start, now, "tinha outra reserva ou viagem em curso até à hora de início");
            if (outcome == Outcome.TRY_AGAIN) {
                break;
            }
            if (outcome == Outcome.BOOKED) {
                made++;
            }
            recurring.handledUntil(booking.id(), start);
            after= start;
        }
        return made;
    }

    private Outcome book(RecurringBooking booking, Instant start, Instant now) {
        var account= accounts.findById(booking.accountId()).orElseThrow();
        if (charges.hasOpenCharges(account.id())) {
            return skip(booking, start, now, "tem um pagamento em falta");
        }
        if (!paymentMethods.hasValidPaymentMethod(account.id())) {
            return skip(booking, start, now, "não tem um meio de pagamento válido");
        }
        if (bookings.activeOf(account.id()).isPresent() || bookings.hasActiveTrip(account.id())) {
            return Outcome.TRY_AGAIN;
        }
        for (var code : recurring.availableAt(booking.hubCode(), booking.vehicleType(), vehicles.minimumBattery())) {
            if (usable(account, code)) {
                var made= bookingRules.book(account.email(), code, start);
                recurring.link(made.id(), booking.id());
                notifications.add(account.id(), BOOKED,
                        "Reservámos o veículo %s no hub %s para %s, como pediu.".formatted(code, booking.hubCode(),
                                WHEN.format(ZonedDateTime.ofInstant(start, booking.schedule().zone()))),
                        now);
                return Outcome.BOOKED;
            }
        }
        return skip(booking, start, now, "não havia nenhum veículo disponível no hub " + booking.hubCode());
    }

    /** The vehicle can be booked by the user now; it stays locked until the end of the transaction. */
    private boolean usable(Account account, String code) {
        var vehicle= vehicles.lock(code);
        if (vehicle.isEmpty() || vehicle.get().state() != VehicleState.AVAILABLE) {
            return false;
        }
        var profile= bookingRules.profileFor(account, vehicle.get());
        return vehicles.permitted(vehicle.get(), profile) && bookings.currentRuleSet(vehicle.get().clientId()).isPresent();
    }

    private Outcome skip(RecurringBooking booking, Instant start, Instant now, String reason) {
        notifications.add(booking.accountId(), SKIPPED,
                "Não foi possível fazer a sua reserva recorrente de %s no hub %s porque %s.".formatted(
                        WHEN.format(ZonedDateTime.ofInstant(start, booking.schedule().zone())), booking.hubCode(), reason),
                now);
        return Outcome.SKIPPED;
    }

    private RecurringBooking own(String email, String id) {
        return recurring.find(id, accountOf(email).id())
                .orElseThrow(() -> BookingException.notFound("Recurring booking not found."));
    }

    private Account accountOf(String email) {
        return bookingRules.accountOf(email);
    }

    private enum Outcome {
        BOOKED,
        SKIPPED,
        TRY_AGAIN
    }
}

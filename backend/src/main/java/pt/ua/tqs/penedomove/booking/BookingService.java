package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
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
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

/**
 * Bookings of US8.1. A booking holds an available vehicle at its hub for a while (20 minutes, BR4); no money is taken
 * when booking. If the trip has not started when the hold ends, the booking expires, the vehicle is offered again and
 * the no-show fee is charged.
 *
 * <p>The vehicle row is always locked before the booking row, by booking, by expiry and by the trip start, so two
 * users booking the same vehicle are decided one after the other and the second one is told it is gone.
 */
@Service
public class BookingService {

    static final String NO_SHOW= "BOOKING_EXPIRED";
    static final String CANCELLED= "BOOKING_CANCELLED";

    private final BookingRepository bookings;
    private final AccountRepository accounts;
    private final ResidentService residents;
    private final VehicleUse vehicles;
    private final PaymentMethodService paymentMethods;
    private final ChargeRepository charges;
    private final NotificationRepository notifications;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration hold;
    private final Duration paymentTime;
    private final Duration maxAdvance;
    private final Duration freeCancellation;

    BookingService(
            BookingRepository bookings,
            AccountRepository accounts,
            ResidentService residents,
            VehicleUse vehicles,
            PaymentMethodService paymentMethods,
            ChargeRepository charges,
            NotificationRepository notifications,
            ApplicationEventPublisher events,
            Clock clock,
            @Value("${penedomove.booking.hold:20m}") Duration hold,
            @Value("${penedomove.payment.time-to-pay:30m}") Duration paymentTime,
            @Value("${penedomove.booking.max-advance:24h}") Duration maxAdvance,
            @Value("${penedomove.booking.free-cancellation:15m}") Duration freeCancellation) {
        this.bookings= bookings;
        this.accounts= accounts;
        this.residents= residents;
        this.vehicles= vehicles;
        this.paymentMethods= paymentMethods;
        this.charges= charges;
        this.notifications= notifications;
        this.events= events;
        this.clock= clock;
        this.hold= hold;
        this.paymentTime= paymentTime;
        this.maxAdvance= maxAdvance;
        this.freeCancellation= freeCancellation;
    }

    /**
     * Books the vehicle for the user from the given start time, or from now if it is null. The start time can be at
     * most 24 hours ahead and not in the past (BR6). The vehicle is reserved at once and held until the start time
     * plus the hold time (BR4). The user needs a payment method, must not owe money (BR8) and must not have another
     * booking or trip (BR7); the vehicle must be available, with enough battery, and of a type the user's profile may
     * use at its client.
     */
    @Transactional
    public Booking book(String email, String vehicleCode, Instant startAt) {
        // Postgres keeps microseconds: the answer must show the instants that are stored.
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var start= startAt == null ? now : startAt.truncatedTo(ChronoUnit.MICROS);
        if (start.isBefore(now)) {
            throw BookingException.invalid("The start time cannot be in the past.");
        }
        if (start.isAfter(now.plus(maxAdvance))) {
            throw BookingException.invalid("A vehicle can be booked at most %d hours in advance."
                    .formatted(maxAdvance.toHours()));
        }
        var eligible= eligible(email, vehicleCode);
        var vehicle= eligible.vehicle();
        var booking= new Booking(UUID.randomUUID().toString(), eligible.account().id(), vehicle.code(), vehicle.hubCode(),
                eligible.rules().id(), eligible.profile(), BookingStatus.ACTIVE, start, start.plus(hold));
        vehicles.reserve(vehicle, email, now);
        try {
            bookings.add(booking);
        } catch (DuplicateKeyException e) {
            if (e.getMessage() != null && e.getMessage().contains("booking_active_vehicle_idx")) {
                throw BookingException.conflict("The vehicle is not available. Someone else may have just booked it.");
            }
            throw BookingException.conflict("You already have an active booking or trip.");
        }
        return booking;
    }

    /**
     * Checks that the user may take the vehicle now, by booking it or by starting an immediate use (US8.3), and
     * locks the vehicle row until the end of the caller's transaction. An ended hold on the vehicle, or of the user,
     * is expired first, without waiting for the scheduled check.
     */
    Eligible eligible(String email, String vehicleCode) {
        if (vehicleCode == null || vehicleCode.isBlank()) {
            throw BookingException.invalid("The vehicle code is required.");
        }
        var code= vehicleCode.strip().toUpperCase(Locale.ROOT);
        var account= accountOf(email);
        expireEndedHoldsFor(account, code);
        requireNoDebt(account);
        if (!paymentMethods.hasValidPaymentMethod(account.id())) {
            throw BookingException.conflict("Add a payment method before booking a vehicle.");
        }
        if (bookings.activeOf(account.id()).isPresent() || bookings.hasActiveTrip(account.id())) {
            throw BookingException.conflict("You already have an active booking or trip.");
        }
        var vehicle= vehicles.lock(code)
                .orElseThrow(() -> BookingException.notFound("Vehicle not found."));
        var profile= profileFor(account, vehicle);
        requireBookable(vehicle, profile);
        var rules= bookings.currentRuleSet(vehicle.clientId())
                .orElseThrow(() -> BookingException.conflict("The vehicle's client has not set its rules of use yet."));
        return new Eligible(account, vehicle, profile, rules);
    }

    /**
     * Cancels the user's active booking and offers the vehicle again. Free up to 15 minutes before the start time; a
     * later cancellation is charged the no-show fee (BR5), as a pending charge announced by {@link NoShowCharged}.
     *
     * @return the cancelled booking and the fee charged, zero if the cancellation was free
     */
    @Transactional
    public Cancellation cancel(String email) {
        var accountId= accountOf(email).id();
        var active= bookings.activeOf(accountId)
                .orElseThrow(() -> BookingException.notFound("You have no active booking."));
        var vehicle= vehicles.lock(active.vehicleCode());
        var booking= bookings.lockIfActive(active.id())
                .orElseThrow(() -> BookingException.notFound("You have no active booking."));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        bookings.close(booking.id(), BookingStatus.CANCELLED, now);
        vehicle.ifPresent(v -> vehicles.release(v, now));
        if (Duration.between(now, booking.startAt()).compareTo(freeCancellation) >= 0) {
            return new Cancellation(booking.id(), booking.vehicleCode(), now, BigDecimal.ZERO);
        }
        var fee= bookings.ruleSet(booking.ruleSetId()).map(RuleSet::noShowFee).orElse(BigDecimal.ZERO);
        if (fee.signum() > 0) {
            var chargeId= charges.add(new NewCharge(accountId, ChargeKind.NO_SHOW, null, booking.id(), fee, now,
                    now.plus(paymentTime)));
            events.publishEvent(new NoShowCharged(booking.id(), accountId, chargeId, fee));
        }
        return new Cancellation(booking.id(), booking.vehicleCode(), now, fee);
    }

    @Transactional(readOnly= true)
    public Optional<Booking> current(String email) {
        return bookings.activeOf(accountOf(email).id());
    }

    /**
     * Expires every active booking whose hold has ended: the vehicle is offered again, the no-show fee of the
     * booking's rule set is left as a pending charge, {@link NoShowCharged} is published and the user is told. Run every few seconds by {@link BookingScheduler}.
     *
     * @return how many bookings expired
     */
    @Transactional
    public int expireEndedHolds() {
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var expired= 0;
        for (var booking : bookings.holdEndedBy(now)) {
            if (expire(booking, now)) {
                expired++;
            }
        }
        return expired;
    }

    /**
     * The booked vehicle went into maintenance (telemetry fault or ticket): the booking is cancelled without a fee
     * and the user is told. Runs in the transaction that changed the vehicle.
     */
    @EventListener
    @Transactional
    public void on(ReservationAtRisk event) {
        bookings.activeForVehicle(event.vehicleId()).ifPresent(booking -> {
            var now= clock.instant();
            bookings.close(booking.id(), BookingStatus.CANCELLED, now);
            notifications.add(booking.accountId(), CANCELLED,
                    "A sua reserva do veículo %s foi cancelada porque o veículo deixou de estar disponível. Não lhe foi cobrado nada."
                            .formatted(booking.vehicleCode()),
                    now);
        });
    }

    /**
     * Expires the hold on the vehicle and the user's own one, if they have ended. The holds of other users on other
     * vehicles are left to {@link BookingScheduler}. They are taken in the order of
     * {@link BookingRepository#holdEndedBy}, so that requests and the scheduled check lock the vehicles in the same
     * order and cannot deadlock.
     */
    private void expireEndedHoldsFor(Account account, String vehicleCode) {
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        Stream.of(bookings.activeForVehicle(vehicleCode), bookings.activeOf(account.id()))
                .flatMap(Optional::stream)
                .filter(booking -> !booking.holdUntil().isAfter(now))
                .distinct()
                .sorted(Comparator.comparing(Booking::holdUntil).thenComparing(Booking::id))
                .forEach(booking -> expire(booking, now));
    }

    private boolean expire(Booking due, Instant now) {
        var vehicle= vehicles.lock(due.vehicleCode());
        var booking= bookings.lockIfActive(due.id()).filter(b -> !b.holdUntil().isAfter(now));
        if (booking.isEmpty()) {
            // started or cancelled since it was read
            return false;
        }
        bookings.close(due.id(), BookingStatus.EXPIRED, now);
        vehicle.ifPresent(v -> vehicles.release(v, now));
        var fee= bookings.ruleSet(due.ruleSetId()).map(RuleSet::noShowFee).orElse(BigDecimal.ZERO);
        if (fee.signum() > 0) {
            var chargeId= charges.add(new NewCharge(due.accountId(), ChargeKind.NO_SHOW, null, due.id(), fee, now,
                    now.plus(paymentTime)));
            events.publishEvent(new NoShowCharged(due.id(), due.accountId(), chargeId, fee));
            notifications.add(due.accountId(), NO_SHOW,
                    "A sua reserva do veículo %s expirou sem a viagem ter começado. Foi cobrada a taxa de não comparência de %s €."
                            .formatted(due.vehicleCode(), fee.toPlainString()),
                    now);
        } else {
            notifications.add(due.accountId(), NO_SHOW,
                    "A sua reserva do veículo %s expirou sem a viagem ter começado.".formatted(due.vehicleCode()), now);
        }
        return true;
    }

    private void requireNoDebt(Account account) {
        if (charges.hasOpenCharges(account.id())) {
            throw BookingException.conflict("You have a charge to pay. Pay it before booking or starting a trip.");
        }
    }

    private void requireBookable(RegisteredVehicle vehicle, UserProfile profile) {
        if (vehicle.state() != VehicleState.AVAILABLE || vehicle.hubCode() == null) {
            throw BookingException.conflict("The vehicle is not available. Someone else may have just booked it.");
        }
        if (vehicle.batteryPercent() < vehicles.minimumBattery()) {
            throw BookingException.conflict("The vehicle's battery is too low to book it.");
        }
        if (!vehicles.permitted(vehicle, profile)) {
            throw BookingException.conflict("Your profile cannot use this type of vehicle at this client.");
        }
    }

    /** What {@link #eligible} checked: who takes the vehicle, which one, as which profile and under which rules. */
    record Eligible(Account account, RegisteredVehicle vehicle, UserProfile profile, RuleSet rules) {
    }

    UserProfile profileFor(Account account, RegisteredVehicle vehicle) {
        return residents.isApprovedResident(account.id(), vehicle.clientId()) ? UserProfile.RESIDENT : UserProfile.TOURIST;
    }

    Account accountOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."));
    }
}

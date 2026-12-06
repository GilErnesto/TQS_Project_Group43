package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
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
            @Value("${penedomove.payment.time-to-pay:30m}") Duration paymentTime) {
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
    }

    /**
     * Books the vehicle for the user. The user needs a payment method, must not owe money (BR8) and must not have
     * another booking or trip; the vehicle must be available, with enough battery, and of a type the user's profile
     * may use at its client.
     */
    @Transactional
    public Booking book(String email, String vehicleCode) {
        if (vehicleCode == null || vehicleCode.isBlank()) {
            throw BookingException.invalid("The vehicle code is required.");
        }
        var account= accountOf(email);
        requireNoDebt(account);
        if (!paymentMethods.hasValidPaymentMethod(account.id())) {
            throw BookingException.conflict("Add a payment method before booking a vehicle.");
        }
        if (bookings.activeOf(account.id()).isPresent() || bookings.hasActiveTrip(account.id())) {
            throw BookingException.conflict("You already have an active booking or trip.");
        }
        var vehicle= vehicles.lock(vehicleCode.strip())
                .orElseThrow(() -> BookingException.notFound("Vehicle not found."));
        var profile= profileFor(account, vehicle);
        requireBookable(vehicle, profile);
        var rules= bookings.currentRuleSet(vehicle.clientId())
                .orElseThrow(() -> BookingException.conflict("The vehicle's client has not set its rules of use yet."));
        // Postgres keeps microseconds: the answer must show the instants that are stored.
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var booking= new Booking(UUID.randomUUID().toString(), account.id(), vehicle.code(), vehicle.hubCode(),
                rules.id(), profile, BookingStatus.ACTIVE, now, now.plus(hold));
        vehicles.reserve(vehicle, email, now);
        try {
            bookings.add(booking);
        } catch (DuplicateKeyException e) {
            throw BookingException.conflict("You already have an active booking or trip.");
        }
        return booking;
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
                    "A sua reserva do veículo %s foi cancelada porque o veículo precisa de manutenção. Não lhe foi cobrado nada."
                            .formatted(booking.vehicleCode()),
                    now);
        });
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

    UserProfile profileFor(Account account, RegisteredVehicle vehicle) {
        return residents.isApprovedResident(account.id(), vehicle.clientId()) ? UserProfile.RESIDENT : UserProfile.TOURIST;
    }

    Account accountOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."));
    }
}

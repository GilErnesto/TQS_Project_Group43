package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeRepository;
import pt.ua.tqs.penedomove.payment.NewCharge;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

/**
 * Trips of US8.2. A trip starts at the hub of the booked vehicle, by the user who booked it, while the booking holds.
 * It ends at a hub of the same client with a free space; the fare is then calculated and left as a pending charge,
 * which the user has 30 minutes to pay (BR8) and which the payments epic collects (US4.2).
 *
 * <p>As for bookings, the vehicle row is locked before the booking or trip row.
 */
@Service
public class TripService {

    static final String REMINDER= "TRIP_ENDING";
    private static final ZoneId LISBON= ZoneId.of("Europe/Lisbon");

    private final BookingRepository bookings;
    private final BookingService bookingRules;
    private final TripRepository trips;
    private final AccountRepository accounts;
    private final VehicleUse vehicles;
    private final ChargeRepository charges;
    private final NotificationRepository notifications;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration grace;
    private final Duration reminderBefore;
    private final Duration paymentTime;

    TripService(
            BookingRepository bookings,
            BookingService bookingRules,
            TripRepository trips,
            AccountRepository accounts,
            VehicleUse vehicles,
            ChargeRepository charges,
            NotificationRepository notifications,
            ApplicationEventPublisher events,
            Clock clock,
            @Value("${penedomove.trip.grace:10m}") Duration grace,
            @Value("${penedomove.trip.reminder-before:10m}") Duration reminderBefore,
            @Value("${penedomove.payment.time-to-pay:30m}") Duration paymentTime) {
        this.bookings= bookings;
        this.bookingRules= bookingRules;
        this.trips= trips;
        this.accounts= accounts;
        this.vehicles= vehicles;
        this.charges= charges;
        this.notifications= notifications;
        this.events= events;
        this.clock= clock;
        this.grace= grace;
        this.reminderBefore= reminderBefore;
        this.paymentTime= paymentTime;
    }

    /**
     * Starts a trip at the given hub, the one where the user is. With a booking, it is the trip of the booking; the
     * vehicle code, if given, must be the booked vehicle. Without one, it is an immediate use of the given vehicle,
     * which must be available there and which the user could book (US8.3).
     */
    @Transactional
    public Trip start(String email, String hubCode, String vehicleCode) {
        var hub= required(hubCode);
        var accountId= accountIdOf(email);
        if (charges.hasOpenCharges(accountId)) {
            throw BookingException.conflict("You have a charge to pay. Pay it before booking or starting a trip.");
        }
        var chosen= vehicleCode == null || vehicleCode.isBlank() ? null : vehicleCode.strip();
        var active= bookings.activeOf(accountId);
        if (active.isEmpty()) {
            if (chosen == null) {
                throw BookingException.conflict(
                        "You have no active booking. Book a vehicle, or choose an available vehicle to use now.");
            }
            return startWithoutBooking(email, hub, chosen);
        }
        var booked= active.get();
        if (chosen != null && !chosen.equals(booked.vehicleCode())) {
            throw BookingException.conflict("You have booked vehicle %s. Use it, or cancel the booking first."
                    .formatted(booked.vehicleCode()));
        }
        var vehicle= vehicles.lock(booked.vehicleCode()).orElseThrow();
        var booking= bookings.lockIfActive(booked.id())
                .orElseThrow(() -> BookingException.conflict("You have no active booking. Book a vehicle first."));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!booking.holdUntil().isAfter(now)) {
            throw BookingException.conflict("Your booking has expired.");
        }
        if (vehicle.state() != VehicleState.RESERVED) {
            throw BookingException.conflict("The vehicle can no longer be used. Book another vehicle.");
        }
        if (!hub.equals(vehicle.hubCode())) {
            throw BookingException.conflict("The vehicle is not at this hub. It is at %s.".formatted(vehicle.hubCode()));
        }
        var trip= new Trip(UUID.randomUUID().toString(), accountId, booking.id(), vehicle.code(), booking.ruleSetId(),
                booking.profile(), vehicle.hubCode(), TripStatus.ACTIVE, now, null, null, null);
        bookings.close(booking.id(), BookingStatus.STARTED, now);
        vehicles.startTrip(vehicle, email, now);
        trips.add(trip);
        return trip;
    }

    private Trip startWithoutBooking(String email, String hub, String vehicleCode) {
        var eligible= bookingRules.eligible(email, vehicleCode);
        var vehicle= eligible.vehicle();
        if (!hub.equals(vehicle.hubCode())) {
            throw BookingException.conflict("The vehicle is not at this hub. It is at %s.".formatted(vehicle.hubCode()));
        }
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var trip= new Trip(UUID.randomUUID().toString(), eligible.account().id(), null, vehicle.code(),
                eligible.rules().id(), eligible.profile(), vehicle.hubCode(), TripStatus.ACTIVE, now, null, null, null);
        vehicles.startTrip(vehicle, email, now);
        try {
            trips.add(trip);
        } catch (DuplicateKeyException e) {
            throw BookingException.conflict("You already have an active booking or trip.");
        }
        return trip;
    }

    @Transactional(readOnly= true)
    public Optional<Trip> current(String email) {
        return trips.activeOf(accountIdOf(email));
    }

    @Transactional(readOnly= true)
    public Optional<Location> vehiclePosition(Trip trip) {
        return vehicles.position(trip.vehicleCode());
    }

    @Transactional(readOnly= true)
    public TripMonth history(String email, YearMonth month) {
        var chosen= month == null ? YearMonth.now(clock.withZone(LISBON)) : month;
        var from= chosen.atDay(1).atStartOfDay(LISBON).toInstant();
        var to= chosen.plusMonths(1).atDay(1).atStartOfDay(LISBON).toInstant();
        var ended= trips.endedBetween(accountIdOf(email), from, to);
        var total= ended.stream().map(PastTrip::finalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TripMonth(chosen.toString(), ended, ended.size(), total);
    }

    /**
     * Ends the user's trip at the given hub: the vehicle is parked there, the fare is calculated from the time used,
     * the tariff and the overtime, and a pending charge is created for it.
     */
    @Transactional
    public Trip end(String email, String hubCode) {
        var hub= required(hubCode);
        var accountId= accountIdOf(email);
        var active= trips.activeOf(accountId)
                .orElseThrow(() -> BookingException.conflict("You have no trip in progress."));
        var vehicle= vehicles.lock(active.vehicleCode()).orElseThrow();
        var trip= trips.lockIfActive(active.id())
                .orElseThrow(() -> BookingException.conflict("You have no trip in progress."));
        var slot= vehicles.lockHub(hub).orElseThrow(() -> BookingException.notFound("Hub not found."));
        if (!slot.clientId().equals(vehicle.clientId())) {
            throw BookingException.conflict("End the trip at a hub of the client that owns the vehicle.");
        }
        if (slot.vehicles() >= slot.capacity()) {
            throw BookingException.conflict("The hub has no free space. End the trip at another hub.");
        }
        var rules= bookings.ruleSet(trip.ruleSetId()).orElseThrow();
        var price= trips.tariff(trip.ruleSetId(), vehicle.type(), trip.profile())
                .orElseThrow(() -> new IllegalStateException("No tariff for %s %s in rule set %s"
                        .formatted(vehicle.type(), trip.profile(), trip.ruleSetId())));
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var fare= Fare.of(trip.startedAt(), now, rules.maxDurationMinutes(), grace, price, rules.overtimeRatePerMinute());
        var ended= trip.ended(slot.hubCode(), now, fare);
        trips.end(ended);
        vehicles.endTrip(vehicle, slot.hubCode(), email, now);
        String chargeId= null;
        if (fare.finalAmount().signum() > 0) {
            chargeId= charges.add(new NewCharge(accountId, ChargeKind.TRIP, trip.id(), null, fare.finalAmount(), now,
                    now.plus(paymentTime)));
        }
        events.publishEvent(new TripEnded(trip.id(), accountId, chargeId, fare.finalAmount()));
        return ended;
    }

    /**
     * Tells the users whose trip reaches its maximum duration within the reminder time (10 minutes) that overtime
     * will be charged after it. Each trip is reminded once. Run by {@link BookingScheduler}.
     *
     * @return how many users were told
     */
    @Transactional
    public int remindTripsNearTheirMaximum() {
        var now= clock.instant();
        var due= trips.toRemind(now.plus(reminderBefore));
        for (var trip : due) {
            var minutes= Math.max(0, Duration.between(now, trip.maximumAt()).toMinutes());
            notifications.add(trip.accountId(), REMINDER,
                    ("A sua viagem com o veículo %s atinge a duração máxima dentro de %d minutos. Termine-a num hub para "
                            + "evitar o custo de tempo extra.").formatted(trip.vehicleCode(), minutes),
                    now);
            trips.markReminded(trip.tripId(), now);
        }
        return due.size();
    }

    private static String required(String hubCode) {
        if (hubCode == null || hubCode.isBlank()) {
            throw BookingException.invalid("The hub code is required.");
        }
        return hubCode.strip().toUpperCase(Locale.ROOT);
    }

    private String accountIdOf(String email) {
        return accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
    }
}

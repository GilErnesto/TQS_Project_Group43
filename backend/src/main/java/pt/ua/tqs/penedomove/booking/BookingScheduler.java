package pt.ua.tqs.penedomove.booking;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Checks the bookings and trips every few seconds. Turned off with {@code penedomove.booking.scheduler.enabled=false}, as the
 * tests do: they call the service themselves, at the moment they choose.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name= "penedomove.booking.scheduler.enabled", havingValue= "true", matchIfMissing= true)
class BookingScheduler {

    private final BookingService bookings;
    private final TripService trips;
    private final RecurringBookingService recurring;

    BookingScheduler(BookingService bookings, TripService trips, RecurringBookingService recurring) {
        this.bookings= bookings;
        this.trips= trips;
        this.recurring= recurring;
    }

    @Scheduled(fixedDelayString= "${penedomove.booking.check-every-ms:15000}")
    void expireEndedHolds() {
        bookings.expireEndedHolds();
    }

    @Scheduled(fixedDelayString= "${penedomove.booking.check-every-ms:15000}")
    void remindTripsNearTheirMaximum() {
        trips.remindTripsNearTheirMaximum();
    }

    @Scheduled(fixedDelayString= "${penedomove.booking.check-every-ms:15000}")
    void createDueRecurringBookings() {
        recurring.createDueBookings();
    }
}

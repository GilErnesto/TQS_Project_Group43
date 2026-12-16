package pt.ua.tqs.penedomove.booking;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Set;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** A recurring booking, with when its next booking starts (null while paused). */
record RecurringBookingResponse(String id, String hubCode, VehicleType vehicleType, Set<DayOfWeek> days, LocalTime time,
        String timeZone, RecurringStatus status, Instant nextStartAt) {

    static RecurringBookingResponse of(RecurringBooking booking, Instant nextStartAt) {
        return new RecurringBookingResponse(booking.id(), booking.hubCode(), booking.vehicleType(),
                booking.schedule().days(), booking.schedule().time(), booking.schedule().zone().getId(), booking.status(),
                nextStartAt);
    }
}

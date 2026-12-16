package pt.ua.tqs.penedomove.booking;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * A recurring booking to set up: the hub, the days and the local time (Lisbon), optionally the vehicle type, and the
 * user's consent to bookings being made on their behalf.
 */
record RecurringBookingRequest(String hubCode, VehicleType vehicleType, Set<DayOfWeek> days, LocalTime time,
        Boolean consent) {
}

package pt.ua.tqs.penedomove.booking;

import java.time.Instant;

/** The vehicle to book and, optionally, when the booking starts (at most 24 hours ahead); now if left out. */
record BookingRequest(String vehicleCode, Instant startAt) {
}

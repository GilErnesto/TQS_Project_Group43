package pt.ua.tqs.penedomove.booking;

import java.time.Instant;

record BookingResponse(String id, String vehicleCode, String hubCode, BookingStatus status, Instant bookedAt,
        Instant holdUntil) {

    static BookingResponse of(Booking booking) {
        return new BookingResponse(booking.id(), booking.vehicleCode(), booking.hubCode(), booking.status(),
                booking.bookedAt(), booking.holdUntil());
    }
}

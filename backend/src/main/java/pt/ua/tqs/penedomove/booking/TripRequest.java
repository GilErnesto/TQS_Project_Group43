package pt.ua.tqs.penedomove.booking;

/**
 * The hub where the user is, to start or end a trip. To start an immediate use without a booking (US8.3), also the
 * vehicle to use.
 */
record TripRequest(String hubCode, String vehicleCode) {
}

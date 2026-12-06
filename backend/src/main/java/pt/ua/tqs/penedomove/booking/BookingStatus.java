package pt.ua.tqs.penedomove.booking;

public enum BookingStatus {
    /** Held for the user until {@code holdUntil}. */
    ACTIVE,
    /** The trip started. */
    STARTED,
    /** The hold ran out without a trip; the no-show fee is charged. */
    EXPIRED,
    /** Ended without a trip and without a fee. */
    CANCELLED
}

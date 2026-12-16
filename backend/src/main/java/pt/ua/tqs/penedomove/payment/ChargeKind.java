package pt.ua.tqs.penedomove.payment;

/** Why a user is charged: a trip, a booking that expired without a trip (no-show) or damage to a vehicle. */
public enum ChargeKind {
    TRIP,
    NO_SHOW,
    DAMAGE
}

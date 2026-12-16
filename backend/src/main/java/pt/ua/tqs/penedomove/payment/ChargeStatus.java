package pt.ua.tqs.penedomove.payment;

/**
 * Where a charge stands. Pending while the user may still pay (BR8); paid once the gateway took the money; unpaid when
 * the payment window closed first; refunded when the money was given back.
 */
public enum ChargeStatus {
    PENDING,
    PAID,
    UNPAID,
    REFUNDED
}

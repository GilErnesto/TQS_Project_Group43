package pt.ua.tqs.penedomove.payment;

/**
 * The outcome of one request to the gateway to pay a charge. Pending while the user has not approved it (MB WAY);
 * expired when the charge's payment window closed before the approval.
 */
public enum PaymentAttemptStatus {
    PENDING,
    SUCCEEDED,
    REFUSED,
    EXPIRED
}

package pt.ua.tqs.penedomove.payment;

import java.time.Instant;

/** How the money of each paid charge is split between PenedoMove (the commission) and the client (US4.4). */
public interface RevenueShareRepository {

    /**
     * Records the commission of a trip or no-show fee that was just paid, with the percentage its client has now; a
     * later change of the percentage does not touch it. Does nothing for a charge that is not paid, for damage, which
     * pays no commission, and for a charge already recorded.
     */
    void record(String chargeId, Instant at);

    /** Reverses the charge's commission, because the money was given back. */
    void reverse(String chargeId, Instant at);
}

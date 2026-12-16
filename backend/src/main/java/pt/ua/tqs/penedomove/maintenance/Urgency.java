package pt.ua.tqs.penedomove.maintenance;

/** How close an open ticket is to its SLA deadline; the screens highlight OVERDUE and DUE_SOON. */
public enum Urgency {
    /** The deadline has passed. */
    OVERDUE,
    /** The deadline is at most the configured time away, or is now. */
    DUE_SOON,
    /** There is more time left than that. */
    ON_TRACK
}

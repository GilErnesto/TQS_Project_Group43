package pt.ua.tqs.penedomove.maintenance;

/** How badly a fault affects the vehicle; it sets the SLA deadline of the ticket. */
public enum Severity {
    /** The vehicle cannot be used. */
    BLOCKING,
    /** The vehicle has a minor fault. */
    MINOR
}

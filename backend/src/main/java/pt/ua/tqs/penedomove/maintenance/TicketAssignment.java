package pt.ua.tqs.penedomove.maintenance;

import java.time.Instant;

/** One change of a ticket's technician: from (null for the first one), to, who made it and when. */
public record TicketAssignment(AccountRef from, AccountRef to, AccountRef changedBy, Instant changedAt) {
}

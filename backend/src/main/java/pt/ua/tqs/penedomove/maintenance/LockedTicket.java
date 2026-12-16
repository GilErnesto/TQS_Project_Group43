package pt.ua.tqs.penedomove.maintenance;

/** What assigning a ticket needs to know, read with the ticket row locked. {@code assigneeId} may be null. */
record LockedTicket(String id, TicketStatus status, String assigneeId) {
}

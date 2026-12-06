package pt.ua.tqs.penedomove.maintenance;

/** An account that a ticket may be assigned to, if it is an active technician. */
record StaffMember(String id, String name, boolean technician, boolean active) {
}

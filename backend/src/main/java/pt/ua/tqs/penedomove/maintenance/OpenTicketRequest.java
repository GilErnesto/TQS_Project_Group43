package pt.ua.tqs.penedomove.maintenance;

record OpenTicketRequest(String vehicleCode, String faultCode, Severity severity) {
}

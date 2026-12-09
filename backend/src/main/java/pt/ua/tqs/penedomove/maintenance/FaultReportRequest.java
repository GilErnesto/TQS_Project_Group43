package pt.ua.tqs.penedomove.maintenance;

record FaultReportRequest(String tripId, String faultCode, Severity severity) {
}

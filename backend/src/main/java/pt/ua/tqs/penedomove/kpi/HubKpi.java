package pt.ua.tqs.penedomove.kpi;

public record HubKpi(String hubCode, String hubName, long trips, long minutesInUse, double utilizationRate) {
}

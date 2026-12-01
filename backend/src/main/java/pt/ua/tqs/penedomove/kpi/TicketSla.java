package pt.ua.tqs.penedomove.kpi;

public record TicketSla(long due, long withinSla, Double withinSlaPct, boolean belowTarget) {
}

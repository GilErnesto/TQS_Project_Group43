package pt.ua.tqs.penedomove.kpi;

public enum SlaPeriod {
    DAY, WEEK;

    public KpiPeriod kpiPeriod() {
        return KpiPeriod.valueOf(name());
    }
}

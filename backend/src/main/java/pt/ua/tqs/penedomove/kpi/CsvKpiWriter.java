package pt.ua.tqs.penedomove.kpi;

import static pt.ua.tqs.penedomove.kpi.KpiText.number;
import static pt.ua.tqs.penedomove.kpi.KpiText.yesNo;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

final class CsvKpiWriter {

    private static final String BYTE_ORDER_MARK= "﻿";

    private final StringBuilder csv= new StringBuilder(BYTE_ORDER_MARK);

    private CsvKpiWriter() {
    }

    static byte[] write(KpiReport report) {
        var writer= new CsvKpiWriter();
        writer.usage(report);
        writer.sla(report.sla());
        return writer.csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void usage(KpiReport report) {
        var usage= report.usage();
        line("PenedoMove: relatório de KPIs");
        line("Organização", report.organisation());
        line("Período", KpiText.period(usage.period()), usage.from().toString(), usage.to().toString());
        line();
        line("Utilização total");
        line("Viagens", "Minutos em uso", "Taxa de utilização");
        var total= usage.total();
        line(String.valueOf(total.trips()), String.valueOf(total.minutesInUse()), number(total.utilizationRate()));
        line();
        line("Utilização por hub");
        line("Hub", "Nome", "Viagens", "Minutos em uso", "Taxa de utilização");
        for (var hub : usage.byHub()) {
            line(hub.hubCode(), hub.hubName(), String.valueOf(hub.trips()), String.valueOf(hub.minutesInUse()),
                    number(hub.utilizationRate()));
        }
        line();
        line("Utilização por tipo de veículo");
        line("Tipo de veículo", "Viagens", "Minutos em uso", "Taxa de utilização");
        for (var type : usage.byVehicleType()) {
            line(KpiText.vehicleType(type.vehicleType()), String.valueOf(type.trips()),
                    String.valueOf(type.minutesInUse()), number(type.utilizationRate()));
        }
        line();
    }

    private void sla(SlaReport sla) {
        var target= number(sla.targets().availabilityPct());
        line("Disponibilidade por hub");
        line("Hub", "Nome", "Dia", "Disponibilidade %", "Meta %", "Abaixo da meta");
        for (var hub : sla.hubs()) {
            line(hub.hubCode(), hub.hubName(), "Período", number(hub.availabilityPct()), target,
                    yesNo(hub.belowTarget()));
            for (var day : hub.days()) {
                line(hub.hubCode(), hub.hubName(), day.date().toString(), number(day.availabilityPct()), target,
                        yesNo(day.belowTarget()));
            }
        }
        line();
        var tickets= sla.tickets();
        line("Tickets de manutenção");
        line("Com prazo no período", "Fechados dentro do SLA", "% dentro do SLA", "Meta %", "Abaixo da meta");
        line(String.valueOf(tickets.due()), String.valueOf(tickets.withinSla()), number(tickets.withinSlaPct()),
                number(sla.targets().ticketsWithinSlaPct()), yesNo(tickets.belowTarget()));
    }

    private void line(String... cells) {
        csv.append(Arrays.stream(cells).map(CsvKpiWriter::cell).collect(Collectors.joining(";"))).append("\r\n");
    }

    private static String cell(String value) {
        if (value.contains(";") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

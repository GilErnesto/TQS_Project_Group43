package pt.ua.tqs.penedomove.kpi;

import static pt.ua.tqs.penedomove.kpi.KpiText.number;
import static pt.ua.tqs.penedomove.kpi.KpiText.yesNo;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;

final class PdfKpiWriter {

    private static final Color BELOW_TARGET= new Color(0xB0, 0x00, 0x20);
    private static final Color HEADER_BACKGROUND= new Color(0xE6, 0xE6, 0xE6);
    private static final Font TITLE= FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font SECTION= FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
    private static final Font BODY= FontFactory.getFont(FontFactory.HELVETICA, 9);
    private static final Font HEADER= FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font HIGHLIGHT= FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Font.NORMAL, BELOW_TARGET);

    private final Document document= new Document(PageSize.A4, 36, 36, 36, 36);

    private PdfKpiWriter() {
    }

    static byte[] write(KpiReport report) {
        var out= new ByteArrayOutputStream();
        var writer= new PdfKpiWriter();
        PdfWriter.getInstance(writer.document, out);
        writer.document.open();
        writer.usage(report);
        writer.sla(report.sla());
        writer.document.close();
        return out.toByteArray();
    }

    private void usage(KpiReport report) {
        var usage= report.usage();
        document.add(new Paragraph("PenedoMove: relatório de KPIs", TITLE));
        document.add(new Paragraph(report.organisation(), BODY));
        document.add(new Paragraph("%s de %s a %s".formatted(KpiText.period(usage.period()), usage.from(), usage.to()), BODY));

        var total= usage.total();
        var totals= table("Viagens", "Minutos em uso", "Taxa de utilização");
        row(totals, false, String.valueOf(total.trips()), String.valueOf(total.minutesInUse()),
                number(total.utilizationRate()));
        section("Utilização total", totals);

        var hubs= table("Hub", "Nome", "Viagens", "Minutos em uso", "Taxa de utilização");
        for (var hub : usage.byHub()) {
            row(hubs, false, hub.hubCode(), hub.hubName(), String.valueOf(hub.trips()),
                    String.valueOf(hub.minutesInUse()), number(hub.utilizationRate()));
        }
        section("Utilização por hub", hubs);

        var types= table("Tipo de veículo", "Viagens", "Minutos em uso", "Taxa de utilização");
        for (var type : usage.byVehicleType()) {
            row(types, false, KpiText.vehicleType(type.vehicleType()), String.valueOf(type.trips()),
                    String.valueOf(type.minutesInUse()), number(type.utilizationRate()));
        }
        section("Utilização por tipo de veículo", types);
    }

    private void sla(SlaReport sla) {
        var target= number(sla.targets().availabilityPct());
        var hubs= table("Hub", "Nome", "Dia", "Disponibilidade %", "Meta %", "Abaixo da meta");
        for (var hub : sla.hubs()) {
            row(hubs, hub.belowTarget(), hub.hubCode(), hub.hubName(), "Período", number(hub.availabilityPct()),
                    target, yesNo(hub.belowTarget()));
            for (var day : hub.days()) {
                row(hubs, day.belowTarget(), hub.hubCode(), hub.hubName(), day.date().toString(),
                        number(day.availabilityPct()), target, yesNo(day.belowTarget()));
            }
        }
        section("Disponibilidade por hub", hubs);

        var tickets= sla.tickets();
        var table= table("Com prazo no período", "Fechados dentro do SLA", "% dentro do SLA", "Meta %", "Abaixo da meta");
        row(table, tickets.belowTarget(), String.valueOf(tickets.due()), String.valueOf(tickets.withinSla()),
                number(tickets.withinSlaPct()), number(sla.targets().ticketsWithinSlaPct()), yesNo(tickets.belowTarget()));
        section("Tickets de manutenção", table);
    }

    private void section(String title, PdfPTable table) {
        var heading= new Paragraph(title, SECTION);
        heading.setSpacingBefore(14);
        heading.setSpacingAfter(6);
        document.add(heading);
        document.add(table);
    }

    private static PdfPTable table(String... headers) {
        var table= new PdfPTable(headers.length);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (var header : headers) {
            var cell= new PdfPCell(new Phrase(header, HEADER));
            cell.setBackgroundColor(HEADER_BACKGROUND);
            table.addCell(cell);
        }
        return table;
    }

    private static void row(PdfPTable table, boolean belowTarget, String... values) {
        for (var value : values) {
            table.addCell(new PdfPCell(new Phrase(value, belowTarget ? HIGHLIGHT : BODY)));
        }
    }
}

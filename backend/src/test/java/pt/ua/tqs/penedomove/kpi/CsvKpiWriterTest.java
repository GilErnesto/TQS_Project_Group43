package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class CsvKpiWriterTest {

    private static final LocalDate FROM= LocalDate.parse("2026-11-30");
    private static final LocalDate TO= LocalDate.parse("2026-12-06");

    static KpiReport report() {
        var usage= new UsageKpis(
                KpiPeriod.WEEK,
                FROM,
                TO,
                new Usage(5, 340, 0.08),
                List.of(new HubKpi("HUB-01", "Centro; Norte", 5, 340, 0.1)),
                List.of(new VehicleTypeKpi(VehicleType.E_BIKE, 5, 340, 0.08)));
        var sla= new SlaReport(
                KpiPeriod.WEEK,
                FROM,
                TO,
                new SlaTargets(95.0, 90.0),
                List.of(new HubSla("HUB-01", "Centro; Norte", 92.9, true, List.of(
                        new DayAvailability(FROM, 91.0, true),
                        new DayAvailability(FROM.plusDays(1), null, false)))),
                new TicketSla(10, 8, 80.0, true));
        return new KpiReport("Demo Municipality", usage, sla);
    }

    private static String text(byte[] csv) {
        return new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
    }

    @Test
    void startsWithAByteOrderMarkSoExcelReadsUtf8() {
        var csv= CsvKpiWriter.write(report());

        assertThat(Arrays.copyOf(csv, 3)).containsExactly(0xEF, 0xBB, 0xBF);
    }

    @Test
    void writesEverySectionWithSemicolonsAndDecimalCommas() {
        var expected= String.join("\r\n",
                "PenedoMove: relatório de KPIs",
                "Organização;Demo Municipality",
                "Período;Semana;2026-11-30;2026-12-06",
                "",
                "Utilização total",
                "Viagens;Minutos em uso;Taxa de utilização",
                "5;340;0,08",
                "",
                "Utilização por hub",
                "Hub;Nome;Viagens;Minutos em uso;Taxa de utilização",
                "HUB-01;\"Centro; Norte\";5;340;0,1",
                "",
                "Utilização por tipo de veículo",
                "Tipo de veículo;Viagens;Minutos em uso;Taxa de utilização",
                "Bicicleta elétrica;5;340;0,08",
                "",
                "Disponibilidade por hub",
                "Hub;Nome;Dia;Disponibilidade %;Meta %;Abaixo da meta",
                "HUB-01;\"Centro; Norte\";Período;92,9;95,0;sim",
                "HUB-01;\"Centro; Norte\";2026-11-30;91,0;95,0;sim",
                "HUB-01;\"Centro; Norte\";2026-12-01;;95,0;não",
                "",
                "Tickets de manutenção",
                "Com prazo no período;Fechados dentro do SLA;% dentro do SLA;Meta %;Abaixo da meta",
                "10;8;80,0;90,0;sim") + "\r\n";

        assertThat(text(CsvKpiWriter.write(report()))).isEqualTo(expected);
    }

    @Test
    void missingTargetsAndValuesStayEmpty() {
        var base= report();
        var sla= new SlaReport(
                KpiPeriod.DAY, FROM, FROM, new SlaTargets(null, null), List.of(), new TicketSla(0, 0, null, false));
        var csv= text(CsvKpiWriter.write(new KpiReport("Demo Municipality", base.usage(), sla)));

        assertThat(csv).contains("\r\n0;0;;;não\r\n");
    }

    @Test
    void quotesInNamesAreEscaped() {
        var base= report();
        var usage= new UsageKpis(KpiPeriod.MONTH, FROM, TO, base.usage().total(),
                List.of(new HubKpi("HUB-02", "Largo \"Velho\"", 0, 0, 0.0)), List.of());
        var csv= text(CsvKpiWriter.write(new KpiReport("Org", usage, base.sla())));

        assertThat(csv).contains("Período;Mês;2026-11-30;2026-12-06")
                .contains("HUB-02;\"Largo \"\"Velho\"\"\";0;0;0,0");
    }
}

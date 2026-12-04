package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;

class KpiExportServiceTest {

    private static final LocalDate DATE= LocalDate.parse("2026-12-02");

    private KpiExportService service;

    @BeforeEach
    void setUp() {
        var report= CsvKpiWriterTest.report();
        var usage= mock(UsageKpiService.class);
        var sla= mock(SlaService.class);
        var clients= mock(ClientRepository.class);
        given(usage.usage("A", KpiPeriod.WEEK, DATE)).willReturn(report.usage());
        given(sla.report("A", KpiPeriod.WEEK, DATE)).willReturn(report.sla());
        given(clients.findById("A")).willReturn(Optional.of(new Client("A", "Demo Municipality", ClientType.MUNICIPALITY)));
        service= new KpiExportService(usage, sla, clients);
    }

    @Test
    void csvHoldsTheDashboardValuesForTheSamePeriod() {
        // Testa: que o ficheiro CSV exportado tem o mesmo conteúdo que o CsvKpiWriter gera para os mesmos dados.
        // Como: mocks de UsageKpiService, SlaService e ClientRepository; exporta a semana de 2026-12-02 em CSV.
        // Espera: nome penedomove-kpis-2026-11-30-2026-12-06.csv, tipo text/csv;charset=UTF-8 e conteúdo igual.
        var file= service.export("A", KpiPeriod.WEEK, DATE, ExportFormat.CSV);

        assertThat(file.filename()).isEqualTo("penedomove-kpis-2026-11-30-2026-12-06.csv");
        assertThat(file.contentType()).isEqualTo("text/csv;charset=UTF-8");
        assertThat(file.content()).isEqualTo(CsvKpiWriter.write(CsvKpiWriterTest.report()));
    }

    @Test
    void pdfIsNamedAfterThePeriod() {
        // Testa: que o PDF exportado recebe o nome do período e o tipo application/pdf.
        // Como: mocks de UsageKpiService, SlaService e ClientRepository; exporta a semana de 2026-12-02 em PDF.
        // Espera: nome penedomove-kpis-2026-11-30-2026-12-06.pdf, tipo application/pdf e conteúdo começado por "%PDF-".
        var file= service.export("A", KpiPeriod.WEEK, DATE, ExportFormat.PDF);

        assertThat(file.filename()).isEqualTo("penedomove-kpis-2026-11-30-2026-12-06.pdf");
        assertThat(file.contentType()).isEqualTo("application/pdf");
        assertThat(new String(Arrays.copyOf(file.content(), 5), StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}

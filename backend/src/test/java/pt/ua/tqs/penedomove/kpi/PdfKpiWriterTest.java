package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PdfKpiWriterTest {

    private static String text(byte[] pdf) throws IOException {
        try (var reader= new PdfReader(pdf)) {
            var extractor= new PdfTextExtractor(reader);
            var text= new StringBuilder();
            for (var page= 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        }
    }

    @Test
    void isAPdfDocument() {
        var pdf= PdfKpiWriter.write(CsvKpiWriterTest.report());

        assertThat(new String(Arrays.copyOf(pdf, 5), StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void showsTheOrganisationPeriodAndEverySection() throws IOException {
        var text= text(PdfKpiWriter.write(CsvKpiWriterTest.report()));

        assertThat(text)
                .contains("PenedoMove: relatório de KPIs")
                .contains("Demo Municipality")
                .contains("Semana de 2026-11-30 a 2026-12-06")
                .contains("Utilização total")
                .contains("Utilização por hub")
                .contains("Utilização por tipo de veículo")
                .contains("Disponibilidade por hub")
                .contains("Tickets de manutenção");
    }

    @Test
    void showsTheSameValuesAsTheDashboard() throws IOException {
        var text= text(PdfKpiWriter.write(CsvKpiWriterTest.report()));

        assertThat(text)
                .contains("0,08")
                .contains("Centro; Norte")
                .contains("Bicicleta elétrica")
                .contains("92,9")
                .contains("91,0")
                .contains("95,0")
                .contains("80,0")
                .contains("90,0");
    }

    @Test
    void marksValuesBelowTheTargetInWords() throws IOException {
        var text= text(PdfKpiWriter.write(CsvKpiWriterTest.report()));

        assertThat(text).contains("Abaixo da meta").contains("sim").contains("não");
    }
}

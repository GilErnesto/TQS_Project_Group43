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
        // Testa: que o ficheiro gerado começa pela assinatura de um documento PDF.
        // Como: gera o PDF a partir do relatório de exemplo e lê os primeiros cinco bytes em US-ASCII.
        // Espera: os bytes lidos são exatamente "%PDF-".
        var pdf= PdfKpiWriter.write(CsvKpiWriterTest.report());

        assertThat(new String(Arrays.copyOf(pdf, 5), StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void showsTheOrganisationPeriodAndEverySection() throws IOException {
        // Testa: que o PDF mostra o título, a organização, o período e os títulos de todas as secções.
        // Como: gera o PDF do relatório de exemplo e extrai o texto de todas as páginas com PdfTextExtractor.
        // Espera: o texto contém o título, "Demo Municipality", "Semana de 2026-11-30 a 2026-12-06" e as cinco secções.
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
        // Testa: que o PDF mostra os mesmos valores do painel, como taxas, nomes de hubs e tipos de veículo.
        // Como: gera o PDF do relatório de exemplo e extrai o texto de todas as páginas.
        // Espera: o texto contém 0,08, "Centro; Norte", "Bicicleta elétrica", 92,9, 91,0, 95,0, 80,0 e 90,0.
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
        // Testa: que os valores abaixo da meta são assinalados por extenso, com "sim" ou "não".
        // Como: gera o PDF do relatório de exemplo, que tem linhas acima e abaixo da meta, e extrai o texto.
        // Espera: o texto contém "Abaixo da meta", "sim" e "não".
        var text= text(PdfKpiWriter.write(CsvKpiWriterTest.report()));

        assertThat(text).contains("Abaixo da meta").contains("sim").contains("não");
    }
}

package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KpiExportTest {

    @Test
    void exportsWithTheSameBytesAreEqual() {
        // Testa: dois ficheiros exportados com o mesmo conteúdo são iguais.
        // Como: cria dois KpiExport com arrays de bytes distintos mas com os mesmos valores.
        // Espera: equals e hashCode coincidem.
        var one= new KpiExport("a.csv", "text/csv", new byte[] {1, 2, 3});
        var other= new KpiExport("a.csv", "text/csv", new byte[] {1, 2, 3});

        assertThat(one).isEqualTo(other).hasSameHashCodeAs(other);
    }

    @Test
    void exportsWithDifferentBytesAreDifferent() {
        // Testa: ficheiros com conteúdo diferente não são iguais.
        // Como: cria dois KpiExport que só diferem num byte.
        // Espera: equals é falso.
        var one= new KpiExport("a.csv", "text/csv", new byte[] {1, 2, 3});
        var other= new KpiExport("a.csv", "text/csv", new byte[] {1, 2, 4});

        assertThat(one).isNotEqualTo(other);
    }

    @Test
    void textShowsTheSizeAndNotTheArrayIdentity() {
        // Testa: o texto do KpiExport não mostra a identidade do array nem o conteúdo.
        // Como: chama toString num ficheiro de 3 bytes.
        // Espera: contém o nome e "3 bytes" e não contém "[B@".
        var text= new KpiExport("a.csv", "text/csv", new byte[] {1, 2, 3}).toString();

        assertThat(text).contains("a.csv").contains("3 bytes").doesNotContain("[B@");
    }
}

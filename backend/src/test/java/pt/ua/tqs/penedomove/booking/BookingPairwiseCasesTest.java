package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BookingPairwiseCasesTest {

    @Test
    void everyPairOfValuesOfTwoParametersAppearsInSomeCase() {
        // Testa: T7, o conjunto gerado cobre todos os pares de valores.
        // Como: para cada par de parâmetros e cada par de valores, procura um caso que o contenha.
        // Espera: nenhum par fica por cobrir.
        var cases= BookingPairwiseCases.pairwise();
        var parameters= BookingPairwiseCases.PARAMETERS;
        for (var i= 0; i < parameters.size(); i++) {
            for (var j= i + 1; j < parameters.size(); j++) {
                var first= parameters.get(i);
                var second= parameters.get(j);
                for (var a : first) {
                    for (var b : second) {
                        assertThat(cases)
                                .as("%s=%s with %s=%s", first.getName(), a, second.getName(), b)
                                .anyMatch(c -> c.get(first.getName()).equals(a) && c.get(second.getName()).equals(b));
                    }
                }
            }
        }
    }

    @Test
    void theSetIsMuchSmallerThanEveryCombination() {
        // Testa: T7, o ganho de usar pares em vez de todas as combinações.
        // Como: compara o número de casos gerados com o produto do tamanho dos parâmetros.
        // Espera: menos de um décimo das combinações.
        assertThat((long) BookingPairwiseCases.pairwise().size())
                .isLessThan(BookingPairwiseCases.everyCombination() / 10);
    }

    @Test
    void theSameInputGivesTheSameCasesEveryRun() {
        // Testa: T7, o conjunto é estável para que os nomes dos testes não mudem entre execuções.
        // Como: gera o conjunto duas vezes.
        // Espera: as duas listas são iguais.
        assertThat(BookingPairwiseCases.pairwise()).isEqualTo(BookingPairwiseCases.pairwise());
    }

    @Test
    void theSetHoldsValidAndInvalidCases() {
        // Testa: T7, o conjunto exercita sucesso e falha.
        // Como: aplica o oráculo a cada caso.
        // Espera: há pelo menos um caso inválido, e o oráculo nomeia o erro de cada um.
        var cases= BookingPairwiseCases.pairwise();

        assertThat(cases).anyMatch(c -> !BookingPairwiseCases.isValid(c));
        assertThat(cases).filteredOn(c -> !BookingPairwiseCases.isValid(c))
                .allSatisfy(c -> assertThat(BookingPairwiseCases.faults(c)).isNotEmpty());
    }
}

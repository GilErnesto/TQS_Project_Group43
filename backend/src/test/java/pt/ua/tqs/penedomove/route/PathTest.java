package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.route.Paths.CRUZAMENTO;
import static pt.ua.tqs.penedomove.route.Paths.FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.FONTE;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.MOINHO;
import static pt.ua.tqs.penedomove.route.Paths.segment;

import org.junit.jupiter.api.Test;

class PathTest {

    @Test
    void onlyTheUphillStretchesCountAsClimb() {
        // Testa: o desnível de um caminho soma as subidas e ignora as descidas.
        // Como: 1000 m a subir 5 % e depois 2000 m a descer 4 %.
        // Espera: 3000 m de comprimento e 50 m de subida.
        var path= Path.EMPTY
                .plus(segment("a", HORTA, CRUZAMENTO, 1000, 5))
                .plus(segment("b", CRUZAMENTO, FETEIRA, 2000, -4));

        assertThat(path.lengthMetres()).isEqualTo(3000.0);
        assertThat(path.climbMetres()).isEqualTo(50.0);
    }

    @Test
    void aStretchRiddenTheOtherWayTurnsItsDescentIntoAClimb() {
        // Testa: reversed() troca o sentido, o declive e a ordem dos pontos de interesse.
        // Como: um troço de 1000 m a descer 5 %, com o Moinho antes da Fonte.
        // Espera: ao contrário sobe 50 m, vai do Cruzamento à Horta e passa primeiro pela Fonte.
        var back= segment("a", HORTA, CRUZAMENTO, 1000, -5, MOINHO, FONTE).reversed();

        assertThat(back.climbMetres()).isEqualTo(50.0);
        assertThat(back.points()).containsExactly(CRUZAMENTO, HORTA);
        assertThat(back.pointsOfInterest()).containsExactly(FONTE, MOINHO);
    }

    @Test
    void theLineAndThePointsOfInterestAreNotRepeatedWhereStretchesMeet() {
        // Testa: o ponto comum a dois troços, e um ponto de interesse ao lado dos dois, aparecem uma vez.
        // Como: Horta-Cruzamento e Cruzamento-Feteira, ambos com a Fonte ao lado.
        // Espera: a linha tem três pontos e só há uma Fonte.
        var path= Path.EMPTY
                .plus(segment("a", HORTA, CRUZAMENTO, 1000, 0, MOINHO, FONTE))
                .plus(segment("b", CRUZAMENTO, FETEIRA, 1000, 0, FONTE));

        assertThat(path.points()).containsExactly(HORTA, CRUZAMENTO, FETEIRA);
        assertThat(path.pointsOfInterest()).containsExactly(MOINHO, FONTE);
    }
}

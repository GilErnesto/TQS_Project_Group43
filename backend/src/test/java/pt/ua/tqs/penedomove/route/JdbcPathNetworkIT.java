package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcPathNetworkIT {

    @Autowired
    private PathNetwork network;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    private PathSegment approved(String id) {
        var matching= network.approved().stream().filter(segment -> segment.id().equals(id)).toList();
        assertThat(matching).as("the approved path %s", id).hasSize(1);
        return matching.getFirst();
    }

    @Test
    void aPathKeepsItsLineLengthAndSlope() {
        // Testa: approved() lê a linha (latitude e longitude pela ordem certa), o comprimento e o declive.
        // Como: base de dados real; caminho de 38.50 a 38.52, pelo ponto 38.51, -28.59, com declive 2,5 %.
        // Espera: os três pontos pela ordem do desenho, cerca de 2823 m e 2,5 %.
        var path= approved(fixtures.path(true, 2.5, 38.50, -28.60, 38.51, -28.59, 38.52, -28.60));

        assertThat(path.points()).containsExactly(
                new Location(38.50, -28.60), new Location(38.51, -28.59), new Location(38.52, -28.60));
        assertThat(path.lengthMetres()).isCloseTo(2823, within(1.0));
        assertThat(path.slopePct()).isEqualTo(2.5);
    }

    @Test
    void aPathThatIsNotApprovedIsNeverRead() {
        // Testa: US5.1, só os caminhos aprovados para bicicletas e trotinetes contam.
        // Como: base de dados real; um caminho com approved a false.
        // Espera: não aparece em approved().
        var id= fixtures.path(false, 0, 38.50, -28.60, 38.52, -28.60);

        assertThat(network.approved()).extracting(PathSegment::id).doesNotContain(id);
    }

    @Test
    void thePointsBesideThePathComeInTheOrderTheyAreMet() {
        // Testa: os pontos de interesse a menos de 100 m do caminho, pela ordem de quem o percorre.
        // Como: Fonte a 3/4 do caminho e Moinho a 1/4, ambos a uns 40 m; a Torre fica a uns 400 m.
        // Espera: Moinho e depois Fonte, com tipo e posição; a Torre não.
        var id= fixtures.path(true, 0, 38.50, -28.60, 38.52, -28.60);
        fixtures.pointOfInterest("Fonte", "POI", 38.515, -28.6005);
        fixtures.pointOfInterest("Moinho", "VIEWPOINT", 38.505, -28.6005);
        fixtures.pointOfInterest("Torre", "POI", 38.510, -28.6050);

        assertThat(approved(id).pointsOfInterest()).containsExactly(
                new PointOfInterest("Moinho", PointKind.VIEWPOINT, 38.505, -28.6005),
                new PointOfInterest("Fonte", PointKind.POI, 38.515, -28.6005));
    }
}

package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.route.Paths.CRUZAMENTO;
import static pt.ua.tqs.penedomove.route.Paths.FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_HORTA;
import static pt.ua.tqs.penedomove.route.Paths.MONTE;
import static pt.ua.tqs.penedomove.route.Paths.flat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RouteFinderTest {

    private static final PathSegment HORTA_CRUZAMENTO= flat("hc", HORTA, CRUZAMENTO);
    private static final PathSegment CRUZAMENTO_FETEIRA= flat("cf", CRUZAMENTO, FETEIRA);
    private static final PathSegment HORTA_MONTE= flat("hm", HORTA, MONTE);
    private static final PathSegment MONTE_CRUZAMENTO= flat("mc", MONTE, CRUZAMENTO);

    private static List<String> described(List<Route> routes) {
        return routes.stream()
                .map(route -> String.join(" ", route.path().segments().stream().map(PathSegment::id).toList())
                        + " > " + route.endHub().code())
                .sorted()
                .toList();
    }

    @Test
    void joinsStretchesUntilAHub() {
        // Testa: um percurso junta troços que se tocam e acaba num hub.
        // Como: Horta-Cruzamento-Feteira; só a Horta e a Feteira têm hub.
        // Espera: um percurso com os dois troços, até à Feteira; nenhum acaba no Cruzamento.
        var routes= RouteFinder.find(HUB_HORTA, List.of(HUB_HORTA, HUB_FETEIRA),
                List.of(HORTA_CRUZAMENTO, CRUZAMENTO_FETEIRA), path -> true);

        assertThat(described(routes)).containsExactly("hc cf > HUB-F");
    }

    @Test
    void aStretchCanBeRiddenInBothDirections() {
        // Testa: os troços servem nos dois sentidos, seja qual for o sentido em que foram desenhados.
        // Como: a mesma rede, mas a partir da Feteira.
        // Espera: um percurso pela ordem inversa, que começa na Feteira e acaba na Horta.
        var routes= RouteFinder.find(HUB_FETEIRA, List.of(HUB_HORTA, HUB_FETEIRA),
                List.of(HORTA_CRUZAMENTO, CRUZAMENTO_FETEIRA), path -> true);

        assertThat(described(routes)).containsExactly("cf hc > HUB-H");
        assertThat(routes.getFirst().path().points()).containsExactly(FETEIRA, CRUZAMENTO, HORTA);
    }

    @Test
    void aLoopBackToTheFirstHubIsARoute() {
        // Testa: um passeio circular, que volta ao hub de partida, também é um percurso.
        // Como: triângulo Horta-Cruzamento-Monte, com hub só na Horta.
        // Espera: o circuito nos dois sentidos, sem ir e voltar pelo mesmo troço.
        var routes= RouteFinder.find(HUB_HORTA, List.of(HUB_HORTA),
                List.of(HORTA_CRUZAMENTO, HORTA_MONTE, MONTE_CRUZAMENTO), path -> true);

        assertThat(described(routes)).containsExactly("hc mc hm > HUB-H", "hm mc hc > HUB-H");
    }

    @Test
    void aPathThatIsNotRideableIsNotExtended() {
        // Testa: o limite (bateria e duração) corta o percurso.
        // Como: Horta-Feteira direto por 2 km ou pelo Monte, com 3 km; só se aceitam até 2 km.
        // Espera: só o percurso direto.
        var routes= RouteFinder.find(HUB_HORTA, List.of(HUB_FETEIRA),
                List.of(HORTA_CRUZAMENTO, CRUZAMENTO_FETEIRA, HORTA_MONTE, MONTE_CRUZAMENTO),
                path -> path.lengthMetres() <= 2000);

        assertThat(described(routes)).containsExactly("hc cf > HUB-F");
    }

    @Test
    void aHubAwayFromThePathsHasNoRoutes() {
        // Testa: um hub que nenhum caminho toca.
        // Como: a rede só liga o Cruzamento ao Monte; a partida é a Horta.
        // Espera: nenhum percurso.
        var routes= RouteFinder.find(HUB_HORTA, List.of(HUB_HORTA, HUB_FETEIRA), List.of(MONTE_CRUZAMENTO), path -> true);

        assertThat(routes).isEmpty();
    }
}

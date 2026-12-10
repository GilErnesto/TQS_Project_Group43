package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static pt.ua.tqs.penedomove.route.Paths.CLIENT;
import static pt.ua.tqs.penedomove.route.Paths.FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_HORTA;
import static pt.ua.tqs.penedomove.route.Paths.MONTE;
import static pt.ua.tqs.penedomove.route.Paths.segment;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class FastestRouteServiceTest {

    private static final String EMAIL= "marta@example.com";
    private static final int MAXIMUM= 3;
    private static final Hub HUB_MONTE= new Hub("HUB-M", CLIENT, "Monte", MONTE, 20, 5);
    /** The health centre where Marta works, some 110 m from the hub at Feteira. */
    private static final Location HEALTH_CENTRE= new Location(38.521, -28.600);
    /** 5 km on the flat: 15 minutes, and 10 % of an e-bike's battery. */
    private static final PathSegment FIVE_KM= segment("five", HORTA, FETEIRA, 5000, 0);

    private ReadyRides rides;
    private PathNetwork network;
    private FastestRouteService service;

    @BeforeEach
    void setUp() {
        rides= mock(ReadyRides.class);
        network= mock(PathNetwork.class);
        service= new FastestRouteService(
                rides, network, new CommutePace(20, 3, 4), new RideEstimator(12, 2, 5, 3, 7), MAXIMUM);
        ride(120, 95, HUB_HORTA, HUB_FETEIRA);
    }

    private void ride(int maximumMinutes, int batteryToSpend, Hub... ends) {
        var bike= new RegisteredVehicle(
                "EB-001", VehicleType.E_BIKE, "Riese 3", CLIENT, "HUB-H", VehicleState.AVAILABLE, 100, null);
        given(rides.of(EMAIL, "EB-001"))
                .willReturn(new ReadyRide(bike, HUB_HORTA, List.of(ends), maximumMinutes, batteryToSpend));
    }

    private void paths(PathSegment... segments) {
        given(network.approved()).willReturn(List.of(segments));
    }

    private List<SuggestedRoute> toTheHealthCentre() {
        return service.suggest(EMAIL, "EB-001", HEALTH_CENTRE);
    }

    @Test
    void aLongerFlatRouteBeatsAShorterSteepOne() {
        // Testa: US5.2, a ordem é pelo tempo estimado, contando com o declive, e não pela distância.
        // Como: 1 km a subir 10 % (3 + 3 minutos) ou 1,6 km planos pelo Monte (4,8 minutos).
        // Espera: primeiro os 1600 m, com 5 minutos, e depois os 1000 m, com 6.
        paths(segment("steep", HORTA, FETEIRA, 1000, 10),
                segment("flat1", HORTA, MONTE, 800, 0), segment("flat2", MONTE, FETEIRA, 800, 0));

        var routes= toTheHealthCentre();

        assertThat(routes).extracting(SuggestedRoute::distanceMetres).containsExactly(1600L, 1000L);
        assertThat(routes).extracting(SuggestedRoute::estimatedMinutes).containsExactly(5, 6);
    }

    @Test
    void routesThatTakeTheSameWholeMinutesAreStillInOrder() {
        // Testa: a ordem usa o tempo exato e não o arredondado que se mostra.
        // Como: 1050 m (3,15 minutos) e 1010 m (3,03); os dois mostram 4 minutos.
        // Espera: primeiro os 1010 m.
        paths(segment("slower", HORTA, FETEIRA, 1050, 0), segment("faster", HORTA, FETEIRA, 1010, 0));

        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::distanceMetres).containsExactly(1010L, 1050L);
    }

    @Test
    void everyRouteEndsAtTheHubClosestToTheDestination() {
        // Testa: o percurso acaba no hub mais perto do destino, mesmo que outro fique mais à mão.
        // Como: o Monte está a 500 m e a Feteira a 5 km; o destino é ao lado da Feteira.
        // Espera: um percurso, até à Feteira.
        ride(120, 95, HUB_HORTA, HUB_MONTE, HUB_FETEIRA);
        paths(FIVE_KM, segment("near", HORTA, MONTE, 500, 0));

        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::endHubCode).containsExactly("HUB-F");
    }

    @Test
    void ifTheClosestHubCannotTakeTheVehicleTheNextOneIsUsed() {
        // Testa: um hub cheio não conta, porque a viagem não podia acabar lá.
        // Como: a Feteira está cheia, por isso não vem nos hubs possíveis; sobram a Horta e o Monte.
        // Espera: um percurso até ao Monte, o mais perto do destino entre os dois.
        ride(120, 95, HUB_HORTA, HUB_MONTE);
        paths(FIVE_KM, segment("near", HORTA, MONTE, 500, 0));

        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::endHubCode).containsExactly("HUB-M");
    }

    @Test
    void thereIsNoWayToRideWhenTheClosestHubIsWhereTheVehicleIs() {
        // Testa: se o hub mais perto do destino é o de partida, não se sugere dar uma volta.
        // Como: destino ao lado da Horta, com um circuito que sai e volta à Horta.
        // Espera: lista vazia.
        paths(FIVE_KM, segment("flat1", HORTA, MONTE, 800, 0), segment("flat2", MONTE, FETEIRA, 800, 0));

        assertThat(service.suggest(EMAIL, "EB-001", new Location(38.499, -28.600))).isEmpty();
    }

    @Test
    void theBatteryMustBeEnoughForTheRoute() {
        // Testa: a bateria que se pode gastar sem tocar na margem de segurança, na fronteira.
        // Como: o percurso gasta 10 %; podem gastar-se 10 % e depois 9 %.
        // Espera: com 10 é sugerido; com 9 não.
        paths(FIVE_KM);

        ride(120, 10, HUB_HORTA, HUB_FETEIRA);
        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::estimatedBatteryPercent).containsExactly(10);
        ride(120, 9, HUB_HORTA, HUB_FETEIRA);
        assertThat(toTheHealthCentre()).isEmpty();
    }

    @Test
    void theEstimatedTimeMustFitTheMaximumDurationOfTheClient() {
        // Testa: a duração máxima do cliente, na fronteira.
        // Como: o percurso demora 15 minutos; o cliente permite 15 e depois 14.
        // Espera: com 15 é sugerido; com 14 não.
        paths(FIVE_KM);

        ride(15, 95, HUB_HORTA, HUB_FETEIRA);
        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::estimatedMinutes).containsExactly(15);
        ride(14, 95, HUB_HORTA, HUB_FETEIRA);
        assertThat(toTheHealthCentre()).isEmpty();
    }

    @Test
    void atMostTheConfiguredNumberOfRoutesIsSuggested() {
        // Testa: o limite de sugestões, aqui 3.
        // Como: quatro caminhos para a Feteira, de 4 km a 1 km.
        // Espera: os três mais rápidos.
        paths(segment("d", HORTA, FETEIRA, 4000, 0), segment("c", HORTA, FETEIRA, 3000, 0),
                segment("b", HORTA, FETEIRA, 2000, 0), segment("a", HORTA, FETEIRA, 1000, 0));

        assertThat(toTheHealthCentre()).extracting(SuggestedRoute::distanceMetres).containsExactly(1000L, 2000L, 3000L);
    }

    @Test
    void aDestinationOutsideTheWorldIsRefused() {
        // Testa: coordenadas impossíveis.
        // Como: latitude 91, longitude -181 e uma latitude que não é um número.
        // Espera: 400 em todas.
        for (var destination : List.of(
                new Location(91.0, 0.0), new Location(0.0, -181.0), new Location(Double.NaN, 0.0))) {
            assertThatThrownBy(() -> service.suggest(EMAIL, "EB-001", destination))
                    .isInstanceOfSatisfying(RouteException.class, e -> {
                        assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(e).hasMessage("The destination is out of range.");
                    });
        }
    }
}

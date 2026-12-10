package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static pt.ua.tqs.penedomove.route.Paths.CLIENT;
import static pt.ua.tqs.penedomove.route.Paths.CRUZAMENTO;
import static pt.ua.tqs.penedomove.route.Paths.FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.FONTE;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_FETEIRA;
import static pt.ua.tqs.penedomove.route.Paths.HUB_HORTA;
import static pt.ua.tqs.penedomove.route.Paths.MIRADOURO;
import static pt.ua.tqs.penedomove.route.Paths.MOINHO;
import static pt.ua.tqs.penedomove.route.Paths.MONTE;
import static pt.ua.tqs.penedomove.route.Paths.flat;
import static pt.ua.tqs.penedomove.route.Paths.segment;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

class ScenicRouteServiceTest {

    private static final String EMAIL= "emma@example.com";
    private static final int SAFETY_MARGIN= 5;
    private static final int MAXIMUM= 3;
    private static final PointOfInterest CAPELA= new PointOfInterest("Capela", PointKind.POI, 38.51, -28.595);
    /** 5 km: 25 minutes, and 10 % of an e-bike's battery. */
    private static final PathSegment FIVE_KM= segment("five", HORTA, FETEIRA, 5000, 0, MOINHO);

    private ResidentService residents;
    private VehicleRegistry vehicles;
    private VehicleUse vehicleUse;
    private HubRepository hubs;
    private PathNetwork network;
    private DurationLimits limits;
    private ScenicRouteService service;

    @BeforeEach
    void setUp() {
        var accounts= mock(AccountRepository.class);
        residents= mock(ResidentService.class);
        vehicles= mock(VehicleRegistry.class);
        vehicleUse= mock(VehicleUse.class);
        hubs= mock(HubRepository.class);
        network= mock(PathNetwork.class);
        limits= mock(DurationLimits.class);
        service= new ScenicRouteService(
                new ReadyRides(accounts, residents, vehicles, vehicleUse, hubs, limits, SAFETY_MARGIN),
                network, new RideEstimator(12, 2, 5, 3, 7), MAXIMUM);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account("a1", "Emma", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.of(120));
        hubsOfTheClient(HUB_HORTA, HUB_FETEIRA);
        bikeWith(100);
    }

    private void hubsOfTheClient(Hub start, Hub other) {
        given(hubs.find("HUB-H")).willReturn(Optional.of(start));
        given(hubs.findAll(CLIENT)).willReturn(List.of(start, other));
    }

    private void bikeWith(int battery) {
        bike(VehicleState.AVAILABLE, "HUB-H", battery);
    }

    private void bike(VehicleState state, String hubCode, int battery) {
        var bike= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Riese 3", CLIENT, hubCode, state, battery, null);
        given(vehicles.find("EB-001")).willReturn(Optional.of(bike));
        given(vehicleUse.permitted(bike, UserProfile.TOURIST)).willReturn(true);
    }

    private void paths(PathSegment... segments) {
        given(network.approved()).willReturn(List.of(segments));
    }

    private List<SuggestedRoute> suggestions() {
        return service.suggest(EMAIL, "EB-001");
    }

    @Test
    void theMostInterestingRouteComesFirstEvenIfItIsLonger() {
        // Testa: US5.1, os percursos são ordenados pelo interesse e não pelo tempo.
        // Como: da Horta à Feteira, direto com o Moinho (1 km) ou pelo Monte com o Miradouro e a Fonte (2 km).
        // Espera: primeiro o do Monte, com 10 minutos, e depois o direto, com 5.
        paths(flat("direct", HORTA, FETEIRA, MOINHO),
                flat("up", HORTA, MONTE, MIRADOURO), flat("down", MONTE, FETEIRA, FONTE));

        // the loops back to Horta see all three points; only the routes that end at Feteira are compared here
        var toFeteira= suggestions().stream().filter(route -> route.endHubCode().equals("HUB-F")).toList();

        assertThat(toFeteira).extracting(SuggestedRoute::estimatedMinutes).containsExactly(10, 5);
        assertThat(toFeteira.getFirst().pointsOfInterest()).containsExactly(MIRADOURO, FONTE);
    }

    @Test
    void withTheSameNumberOfPointsTheOneWithMoreViewpointsWins() {
        // Testa: o desempate entre percursos com o mesmo número de pontos de interesse.
        // Como: para a Feteira, 1 km com o Moinho ou 2 km com o Miradouro, sem poder dar a volta completa.
        // Espera: primeiro o do miradouro, apesar de ser mais longo.
        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.of(10));
        paths(flat("direct", HORTA, FETEIRA, MOINHO),
                flat("up", HORTA, MONTE, MIRADOURO), flat("down", MONTE, FETEIRA));

        assertThat(suggestions()).extracting(route -> route.pointsOfInterest().getFirst())
                .containsExactly(MIRADOURO, MOINHO);
    }

    @Test
    void aRouteWithNothingToSeeIsNotScenic() {
        // Testa: um percurso sem miradouros nem pontos de interesse não é sugerido.
        // Como: um único caminho, sem nada ao lado.
        // Espera: lista vazia.
        paths(flat("plain", HORTA, FETEIRA));

        assertThat(suggestions()).isEmpty();
    }

    @Test
    void theBatteryMustLeaveTheSafetyMarginAtTheEnd() {
        // Testa: a margem de segurança de 5 % da US5.1, na fronteira.
        // Como: o percurso gasta 10 %; a bicicleta tem 15 % e depois 14 %.
        // Espera: com 15 % é sugerido (chega com 5 %); com 14 % não.
        paths(FIVE_KM);

        bikeWith(15);
        assertThat(suggestions()).extracting(SuggestedRoute::estimatedBatteryPercent).containsExactly(10);
        bikeWith(14);
        assertThat(suggestions()).isEmpty();
    }

    @Test
    void theEstimatedTimeMustFitTheMaximumDurationOfTheClient() {
        // Testa: a duração máxima do cliente, na fronteira.
        // Como: o percurso demora 25 minutos; o cliente permite 25 e depois 24.
        // Espera: com 25 é sugerido; com 24 não.
        paths(FIVE_KM);

        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.of(25));
        assertThat(suggestions()).extracting(SuggestedRoute::estimatedMinutes).containsExactly(25);
        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.of(24));
        assertThat(suggestions()).isEmpty();
    }

    @Test
    void aFullHubIsNotAnEndUnlessTheVehicleLeftItsOwnSpaceThere() {
        // Testa: o percurso acaba num hub onde a viagem pode terminar.
        // Como: Horta e Feteira cheias; há um caminho entre elas e um circuito que volta à Horta.
        // Espera: só o circuito, porque o lugar que o veículo deixa na Horta fica livre.
        hubsOfTheClient(new Hub("HUB-H", CLIENT, "Horta", HORTA, 20, 20),
                new Hub("HUB-F", CLIENT, "Feteira", FETEIRA, 20, 20));
        paths(flat("direct", HORTA, FETEIRA, FONTE),
                flat("a", HORTA, CRUZAMENTO, MOINHO), flat("b", CRUZAMENTO, MONTE), flat("c", MONTE, HORTA, MIRADOURO));

        assertThat(suggestions()).extracting(SuggestedRoute::endHubCode).containsExactly("HUB-H");
    }

    @Test
    void aLoopIsSuggestedOnceAndNotOncePerDirection() {
        // Testa: o mesmo circuito nos dois sentidos é uma só sugestão.
        // Como: triângulo Horta-Cruzamento-Monte com um miradouro.
        // Espera: uma sugestão, com o resumo completo do percurso.
        paths(flat("a", HORTA, CRUZAMENTO), flat("b", CRUZAMENTO, MONTE), flat("c", MONTE, HORTA, MIRADOURO));

        var loops= suggestions();

        assertThat(loops).hasSize(1);
        var loop= loops.getFirst();
        assertThat(loop.endHubName()).isEqualTo("Horta");
        assertThat(loop.distanceMetres()).isEqualTo(3000L);
        assertThat(loop.climbMetres()).isEqualTo(0L);
        assertThat(loop.estimatedMinutes()).isEqualTo(15);
        assertThat(loop.path()).hasSize(4);
        assertThat(loop.path().getFirst()).isEqualTo(HORTA);
        assertThat(loop.path().getLast()).isEqualTo(HORTA);
    }

    @Test
    void atMostTheConfiguredNumberOfRoutesIsSuggested() {
        // Testa: o limite de sugestões, aqui 3, corta os percursos menos interessantes.
        // Como: quatro caminhos diretos para a Feteira, com 1, 2, 3 e 4 pontos, sem tempo para voltar.
        // Espera: os de 4, 3 e 2 pontos.
        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.of(5));
        paths(flat("one", HORTA, FETEIRA, MOINHO),
                flat("two", HORTA, FETEIRA, MOINHO, FONTE),
                flat("three", HORTA, FETEIRA, MOINHO, FONTE, CAPELA),
                flat("four", HORTA, FETEIRA, MOINHO, FONTE, CAPELA, MIRADOURO));

        assertThat(suggestions()).extracting(route -> route.pointsOfInterest().size()).containsExactly(4, 3, 2);
    }

    @Test
    void theVehicleCodeIsAcceptedInLowerCase() {
        // Testa: o código do veículo não depende de maiúsculas.
        // Como: pede eb-001.
        // Espera: a sugestão do EB-001.
        paths(FIVE_KM);

        assertThat(service.suggest(EMAIL, " eb-001 ")).hasSize(1);
    }

    @Test
    void theVehicleIAlreadyBookedStillHasSuggestions() {
        // Testa: depois de reservar, o veículo fica RESERVED e os percursos continuam a aparecer.
        // Como: EB-001 reservado no hub.
        // Espera: uma sugestão.
        bike(VehicleState.RESERVED, "HUB-H", 100);
        paths(FIVE_KM);

        assertThat(suggestions()).hasSize(1);
    }

    @Test
    void anUnknownVehicleIsNotFound() {
        // Testa: um código que não existe.
        // Como: o registo não conhece o EB-999.
        // Espera: 404.
        given(vehicles.find("EB-999")).willReturn(Optional.empty());

        assertRefused("EB-999", HttpStatus.NOT_FOUND, "Vehicle not found.");
    }

    @Test
    void aVehicleReservedForResidentsIsHiddenFromTouristsButNotFromResidents() {
        // Testa: BR9, um veículo só para residentes não se mostra a um turista.
        // Como: só o perfil RESIDENT pode usar o EB-001; a Emma é turista e depois residente aprovada.
        // Espera: 404 para a turista, uma sugestão para a residente.
        paths(FIVE_KM);
        var bike= new RegisteredVehicle(
                "EB-001", VehicleType.E_BIKE, "Riese 3", CLIENT, "HUB-H", VehicleState.AVAILABLE, 100, null);
        given(vehicleUse.permitted(bike, UserProfile.TOURIST)).willReturn(false);
        given(vehicleUse.permitted(bike, UserProfile.RESIDENT)).willReturn(true);

        assertRefused("EB-001", HttpStatus.NOT_FOUND, "Vehicle not found.");
        given(residents.isApprovedResident("a1", CLIENT)).willReturn(true);
        assertThat(suggestions()).hasSize(1);
    }

    @Test
    void aVehicleThatCannotLeaveAHubHasNoRoutes() {
        // Testa: só há percursos para um veículo que se possa reservar e que esteja num hub.
        // Como: EB-001 em manutenção e depois disponível, mas fora de um hub.
        // Espera: 409 nos dois casos.
        var message= "The vehicle is not at a hub ready to be used.";

        bike(VehicleState.MAINTENANCE, "HUB-H", 100);
        assertRefused("EB-001", HttpStatus.CONFLICT, message);
        bike(VehicleState.AVAILABLE, null, 100);
        assertRefused("EB-001", HttpStatus.CONFLICT, message);
    }

    @Test
    void aClientWithoutRulesHasNoRoutes() {
        // Testa: sem regras de uso não há duração máxima para comparar.
        // Como: o cliente do veículo ainda não tem regras.
        // Espera: 409, com a mesma mensagem da reserva.
        given(limits.maximumMinutes(CLIENT)).willReturn(Optional.empty());

        assertRefused("EB-001", HttpStatus.CONFLICT, "The vehicle's client has not set its rules of use yet.");
    }

    private void assertRefused(String vehicleCode, HttpStatus status, String message) {
        assertThatThrownBy(() -> service.suggest(EMAIL, vehicleCode))
                .isInstanceOfSatisfying(RouteException.class, e -> {
                    assertThat(e.status()).isEqualTo(status);
                    assertThat(e).hasMessage(message);
                });
    }
}

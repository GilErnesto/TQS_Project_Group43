package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.hub.Location;

class HubMapServiceTest {

    private static final String EMAIL= "emma@example.com";
    private static final Hub HORTA= new Hub("HUB-01", "client-1", "Horta", new Location(38.53, -28.63), 20, 3);
    private static final Hub FETEIRA= new Hub("HUB-02", "client-1", "Feteira", new Location(38.58, -28.69), 10, 0);

    private VehicleSearchService vehicleSearch;
    private HubRepository hubs;
    private HubMapService service;

    @BeforeEach
    void setUp() {
        vehicleSearch= mock(VehicleSearchService.class);
        hubs= mock(HubRepository.class);
        service= new HubMapService(vehicleSearch, hubs);
    }

    private void available(HubAvailability... found) {
        given(vehicleSearch.search(EMAIL, VehicleSearch.of(null, null, null, null))).willReturn(List.of(found));
    }

    private static HubAvailability horta(AvailableVehicle... vehicles) {
        return new HubAvailability("HUB-01", "Horta", null, List.of(vehicles));
    }

    @Test
    void everyHubIsListedWithItsNameAndLocationEvenWithoutVehicles() {
        // Testa: que o mapa lista todos os hubs ativos, com nome e posição, também os que não têm veículos.
        // Como: mock do repositório com Horta e Feteira; mock da pesquisa só com veículos na Horta.
        // Espera: dois hubs pela ordem do repositório, com código, nome, lat e lon de cada um.
        given(hubs.findAll(null)).willReturn(List.of(HORTA, FETEIRA));
        available(horta(new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80)));

        var map= service.map(EMAIL, null);

        assertThat(map).extracting(HubOnMap::code).containsExactly("HUB-01", "HUB-02");
        assertThat(map).extracting(HubOnMap::name).containsExactly("Horta", "Feteira");
        assertThat(map).extracting(HubOnMap::lat).containsExactly(38.53, 38.58);
        assertThat(map).extracting(HubOnMap::lon).containsExactly(-28.63, -28.69);
    }

    @Test
    void eachHubCarriesItsClientId() {
        // Testa: que cada hub do mapa traz o identificador do cliente a que pertence.
        // Como: mock do repositório com Horta e Feteira, ambas do client-1; pesquisa sem veículos.
        // Espera: os dois hubs do mapa têm clientId client-1.
        given(hubs.findAll(null)).willReturn(List.of(HORTA, FETEIRA));
        available();

        var map= service.map(EMAIL, null);

        assertThat(map).extracting(HubOnMap::clientId).containsExactly("client-1", "client-1");
    }

    @Test
    void countsTheAvailableVehiclesOfEachTypeAtEachHub() {
        // Testa: que cada hub traz o número de veículos disponíveis por tipo.
        // Como: mock da pesquisa com duas bicicletas e uma trotinete na Horta e nada na Feteira.
        // Espera: Horta com E_BIKE 2 e E_SCOOTER 1; Feteira com 0 nos dois tipos.
        given(hubs.findAll(null)).willReturn(List.of(HORTA, FETEIRA));
        available(horta(
                new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80),
                new AvailableVehicle("EB-002", VehicleType.E_BIKE, 55),
                new AvailableVehicle("ES-001", VehicleType.E_SCOOTER, 90)));

        var map= service.map(EMAIL, null);

        assertThat(map.get(0).available()).isEqualTo(Map.of(VehicleType.E_BIKE, 2, VehicleType.E_SCOOTER, 1));
        assertThat(map.get(1).available()).isEqualTo(Map.of(VehicleType.E_BIKE, 0, VehicleType.E_SCOOTER, 0));
    }

    @Test
    void countsOnlyWhatTheSearchOffersToThisUser() {
        // Testa: que a contagem usa a pesquisa do utilizador, com a bateria mínima e as permissões do perfil.
        // Como: mock da pesquisa; verifica o pedido feito sem filtros de hub, tipo ou posição.
        // Espera: o serviço de pesquisa é chamado com o email do utilizador e uma pesquisa sem filtros.
        given(hubs.findAll(null)).willReturn(List.of(HORTA));
        available();

        service.map(EMAIL, null);

        verify(vehicleSearch).search(EMAIL, VehicleSearch.of(null, null, null, null));
    }

    @Test
    void aClientIdLimitsTheMapToTheHubsOfThatClient() {
        // Testa: que o parâmetro clientId limita os hubs do mapa ao cliente indicado.
        // Como: mock do repositório que só devolve a Horta para o cliente client-1.
        // Espera: o mapa tem só a Horta e o repositório foi consultado com client-1.
        given(hubs.findAll("client-1")).willReturn(List.of(HORTA));
        available(horta(new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80)));

        var map= service.map(EMAIL, "client-1");

        assertThat(map).extracting(HubOnMap::code).containsExactly("HUB-01");
        verify(hubs).findAll("client-1");
    }

    @Test
    void vehiclesOfAHubOutsideTheMapAreIgnored() {
        // Testa: que veículos de um hub que não está no mapa (outro cliente) não aparecem nem causam erro.
        // Como: mock do repositório só com a Feteira; a pesquisa devolve veículos na Horta.
        // Espera: o mapa tem só a Feteira, com zero veículos de cada tipo.
        given(hubs.findAll("client-1")).willReturn(List.of(FETEIRA));
        available(horta(new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80)));

        var map= service.map(EMAIL, "client-1");

        assertThat(map).hasSize(1);
        assertThat(map.getFirst().available()).isEqualTo(Map.of(VehicleType.E_BIKE, 0, VehicleType.E_SCOOTER, 0));
    }
}

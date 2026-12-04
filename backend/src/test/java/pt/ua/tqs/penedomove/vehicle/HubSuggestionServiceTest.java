package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.hub.Location;

class HubSuggestionServiceTest {

    private static final String EMAIL= "emma@example.com";
    private static final int MAXIMUM= 3;
    private static final Location HORTA= new Location(38.53, -28.63);
    private static final Location EMMA= new Location(38.60, -28.70);
    private static final Hub EMPTY_HUB= new Hub("HUB-00", "client", "Horta", HORTA, 20, 0);

    private VehicleSearchService vehicleSearch;
    private HubRepository hubs;
    private HubSuggestionService service;

    @BeforeEach
    void setUp() {
        vehicleSearch= mock(VehicleSearchService.class);
        hubs= mock(HubRepository.class);
        given(hubs.find("HUB-00")).willReturn(Optional.of(EMPTY_HUB));
        service= new HubSuggestionService(vehicleSearch, hubs, MAXIMUM);
    }

    private static HubAvailability hub(String code, long metres) {
        return new HubAvailability(code, "Hub " + code, metres, List.of(
                new AvailableVehicle("EB-" + code, VehicleType.E_BIKE, 80)));
    }

    private void nearestHubsFrom(Location origin, VehicleType type, HubAvailability... found) {
        given(vehicleSearch.search(EMAIL, new VehicleSearch(null, type, origin))).willReturn(List.of(found));
    }

    private static List<String> codesOf(List<HubAvailability> hubs) {
        return hubs.stream().map(HubAvailability::hubCode).toList();
    }

    @Test
    void suggestsAtMostTheConfiguredNumberOfHubsNearestFirst() {
        // Testa: que sugere no máximo o limite configurado de hubs, do mais próximo para o mais distante.
        // Como: mock de busca devolve HUB-01 a HUB-04 (100 a 400 m) de HORTA; pesquisa HUB-00 e E_BIKE.
        // Espera: a lista contém só HUB-01, HUB-02 e HUB-03, por esta ordem.
        nearestHubsFrom(HORTA, VehicleType.E_BIKE,
                hub("HUB-01", 100), hub("HUB-02", 200), hub("HUB-03", 300), hub("HUB-04", 400));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_BIKE, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02", "HUB-03");
    }

    @Test
    void theLimitIsConfigurable() {
        // Testa: que o limite de hubs sugeridos pode ser outro valor, aqui 1, e não só o padrão.
        // Como: serviço criado com limite 1; mock devolve HUB-01 (100 m) e HUB-02 (200 m) de HORTA, sem tipo.
        // Espera: a lista contém apenas HUB-01.
        service= new HubSuggestionService(vehicleSearch, hubs, 1);
        nearestHubsFrom(HORTA, null, hub("HUB-01", 100), hub("HUB-02", 200));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01");
    }

    @Test
    void theSearchedHubIsNeverSuggested() {
        // Testa: que o hub pesquisado (HUB-00) nunca é sugerido, mesmo sendo o mais próximo com 0 m.
        // Como: mock devolve HUB-00 a 0 m e HUB-01 a HUB-03 (100 a 300 m) de HORTA; pesquisa HUB-00 sem tipo.
        // Espera: a lista contém HUB-01, HUB-02 e HUB-03, sem HUB-00.
        nearestHubsFrom(HORTA, null,
                hub("HUB-00", 0), hub("HUB-01", 100), hub("HUB-02", 200), hub("HUB-03", 300));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02", "HUB-03");
    }

    @Test
    void theHubCodeIsMatchedIgnoringCase() {
        // Testa: que o código do hub pesquisado é comparado sem distinguir maiúsculas de minúsculas.
        // Como: pesquisa "hub-00" em minúsculas; mock devolve HUB-00 a 0 m e HUB-01 a 100 m de HORTA.
        // Espera: a lista contém só HUB-01, porque HUB-00 é excluído apesar da diferença de caixa.
        nearestHubsFrom(HORTA, null, hub("HUB-00", 0), hub("HUB-01", 100));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("hub-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01");
    }

    @Test
    void distancesAreMeasuredFromTheUserLocationWhenThereIsOne() {
        // Testa: que as distâncias partem da localização do utilizador quando ela é enviada.
        // Como: pesquisa com lat/lon da Emma e E_SCOOTER; mock devolve HUB-02 a 100 m e HUB-01 a 900 m.
        // Espera: HUB-02 aparece antes de HUB-01, por ordem de distância.
        nearestHubsFrom(EMMA, VehicleType.E_SCOOTER, hub("HUB-02", 100), hub("HUB-01", 900));

        var suggested= service.suggestions(EMAIL,
                VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, EMMA.lat(), EMMA.lon()));

        assertThat(codesOf(suggested)).containsExactly("HUB-02", "HUB-01");
    }

    @Test
    void withoutTheUserLocationDistancesAreMeasuredFromTheSearchedHub() {
        // Testa: que, sem localização do utilizador, as distâncias partem do hub pesquisado.
        // Como: pesquisa HUB-00 com E_SCOOTER e sem lat/lon, logo a origem é a posição de HORTA.
        // Espera: a lista tem HUB-01 (100 m) antes de HUB-02 (900 m).
        nearestHubsFrom(HORTA, VehicleType.E_SCOOTER, hub("HUB-01", 100), hub("HUB-02", 900));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02");
    }

    @Test
    void withoutAHubTheNearestHubsToTheUserAreSuggested() {
        // Testa: que, sem hub pesquisado, se sugerem os hubs mais próximos do utilizador.
        // Como: sem hubCode, usa lat/lon da Emma; mock devolve HUB-01 a 100 m e HUB-02 a 200 m.
        // Espera: a lista tem HUB-01 e HUB-02, e o repositório de hubs nunca é consultado.
        nearestHubsFrom(EMMA, null, hub("HUB-01", 100), hub("HUB-02", 200));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of(null, null, EMMA.lat(), EMMA.lon()));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02");
        verify(hubs, never()).find(any());
    }

    @Test
    void keepsTheTypeOfTheSearchAndSearchesEveryHub() {
        // Testa: que o tipo pedido se mantém na busca e que a busca não fica presa a um hub.
        // Como: pesquisa HUB-00 com E_SCOOTER e sem localização; a origem usada é a posição de HORTA.
        // Espera: a busca é chamada uma vez com o tipo E_SCOOTER, sem hub e com origem em HORTA.
        service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null));

        verify(vehicleSearch).search(EMAIL, new VehicleSearch(null, VehicleType.E_SCOOTER, HORTA));
    }

    @Test
    void noHubWithVehiclesMeansNoSuggestions() {
        // Testa: que, quando nenhum hub tem veículos do tipo pedido, não há sugestões.
        // Como: mock devolve lista vazia para E_SCOOTER a partir de HORTA; pesquisa HUB-00 com E_SCOOTER.
        // Espera: o resultado é uma lista vazia.
        nearestHubsFrom(HORTA, VehicleType.E_SCOOTER);

        assertThat(service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null)))
                .isEmpty();
    }

    @Test
    void withoutALocationOrAHubThereIsNothingToMeasureFrom() {
        // Testa: que uma pesquisa sem hub nem localização é recusada, pois não há ponto de partida.
        // Como: pesquisa só com E_BIKE, sem hubCode, lat nem lon.
        // Espera: InvalidSearchException com a mensagem de localização ou hub, e a busca nunca é chamada.
        assertThatThrownBy(() -> service.suggestions(EMAIL, VehicleSearch.of(null, VehicleType.E_BIKE, null, null)))
                .isInstanceOf(InvalidSearchException.class)
                .hasMessage("A location or a hub is needed to find the nearest hubs");
        verify(vehicleSearch, never()).search(any(), any());
    }

    @Test
    void anUnknownOrRemovedHubIsNotFound() {
        // Testa: que um hub desconhecido ou removido lança UnknownHubException, sem buscar veículos.
        // Como: o repositório devolve vazio para HUB-99; pesquisa com HUB-99 e a posição da Emma.
        // Espera: UnknownHubException com a mensagem "Hub not found" e a busca nunca é chamada.
        given(hubs.find("HUB-99")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.suggestions(EMAIL, VehicleSearch.of("HUB-99", null, EMMA.lat(), EMMA.lon())))
                .isInstanceOf(UnknownHubException.class)
                .hasMessage("Hub not found");
        verify(vehicleSearch, never()).search(any(), any());
    }
}

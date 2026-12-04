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
        nearestHubsFrom(HORTA, VehicleType.E_BIKE,
                hub("HUB-01", 100), hub("HUB-02", 200), hub("HUB-03", 300), hub("HUB-04", 400));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_BIKE, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02", "HUB-03");
    }

    @Test
    void theLimitIsConfigurable() {
        service= new HubSuggestionService(vehicleSearch, hubs, 1);
        nearestHubsFrom(HORTA, null, hub("HUB-01", 100), hub("HUB-02", 200));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01");
    }

    @Test
    void theSearchedHubIsNeverSuggested() {
        nearestHubsFrom(HORTA, null,
                hub("HUB-00", 0), hub("HUB-01", 100), hub("HUB-02", 200), hub("HUB-03", 300));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02", "HUB-03");
    }

    @Test
    void theHubCodeIsMatchedIgnoringCase() {
        nearestHubsFrom(HORTA, null, hub("HUB-00", 0), hub("HUB-01", 100));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("hub-00", null, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01");
    }

    @Test
    void distancesAreMeasuredFromTheUserLocationWhenThereIsOne() {
        nearestHubsFrom(EMMA, VehicleType.E_SCOOTER, hub("HUB-02", 100), hub("HUB-01", 900));

        var suggested= service.suggestions(EMAIL,
                VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, EMMA.lat(), EMMA.lon()));

        assertThat(codesOf(suggested)).containsExactly("HUB-02", "HUB-01");
    }

    @Test
    void withoutTheUserLocationDistancesAreMeasuredFromTheSearchedHub() {
        nearestHubsFrom(HORTA, VehicleType.E_SCOOTER, hub("HUB-01", 100), hub("HUB-02", 900));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02");
    }

    @Test
    void withoutAHubTheNearestHubsToTheUserAreSuggested() {
        nearestHubsFrom(EMMA, null, hub("HUB-01", 100), hub("HUB-02", 200));

        var suggested= service.suggestions(EMAIL, VehicleSearch.of(null, null, EMMA.lat(), EMMA.lon()));

        assertThat(codesOf(suggested)).containsExactly("HUB-01", "HUB-02");
        verify(hubs, never()).find(any());
    }

    @Test
    void keepsTheTypeOfTheSearchAndSearchesEveryHub() {
        service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null));

        verify(vehicleSearch).search(EMAIL, new VehicleSearch(null, VehicleType.E_SCOOTER, HORTA));
    }

    @Test
    void noHubWithVehiclesMeansNoSuggestions() {
        nearestHubsFrom(HORTA, VehicleType.E_SCOOTER);

        assertThat(service.suggestions(EMAIL, VehicleSearch.of("HUB-00", VehicleType.E_SCOOTER, null, null)))
                .isEmpty();
    }

    @Test
    void withoutALocationOrAHubThereIsNothingToMeasureFrom() {
        assertThatThrownBy(() -> service.suggestions(EMAIL, VehicleSearch.of(null, VehicleType.E_BIKE, null, null)))
                .isInstanceOf(InvalidSearchException.class)
                .hasMessage("A location or a hub is needed to find the nearest hubs");
        verify(vehicleSearch, never()).search(any(), any());
    }

    @Test
    void anUnknownOrRemovedHubIsNotFound() {
        given(hubs.find("HUB-99")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.suggestions(EMAIL, VehicleSearch.of("HUB-99", null, EMMA.lat(), EMMA.lon())))
                .isInstanceOf(UnknownHubException.class)
                .hasMessage("Hub not found");
        verify(vehicleSearch, never()).search(any(), any());
    }
}

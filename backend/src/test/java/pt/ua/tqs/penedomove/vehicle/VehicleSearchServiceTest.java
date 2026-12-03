package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VehicleSearchServiceTest {

    private static final int MINIMUM_BATTERY= 25;

    private VehicleSearchRepository repository;
    private VehicleSearchService service;

    @BeforeEach
    void setUp() {
        repository= mock(VehicleSearchRepository.class);
        service= new VehicleSearchService(repository, MINIMUM_BATTERY);
    }

    @Test
    void usesTheConfiguredMinimumBattery() {
        var search= VehicleSearch.of(null, null, null, null);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of(
                new AvailableVehicleRow("HUB-01", "Centro", null, "EB-001", VehicleType.E_BIKE, 90)));

        assertThat(service.search(search)).hasSize(1);
    }

    @Test
    void groupsVehiclesByHubKeepingTheRepositoryOrder() {
        var search= VehicleSearch.of(null, null, 40.64, -8.65);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of(
                new AvailableVehicleRow("HUB-02", "Miradouro", 300L, "ES-004", VehicleType.E_SCOOTER, 95),
                new AvailableVehicleRow("HUB-02", "Miradouro", 300L, "EB-002", VehicleType.E_BIKE, 60),
                new AvailableVehicleRow("HUB-01", "Centro", 1200L, "EB-001", VehicleType.E_BIKE, 80)));

        assertThat(service.search(search)).containsExactly(
                new HubAvailability("HUB-02", "Miradouro", 300L, List.of(
                        new AvailableVehicle("ES-004", VehicleType.E_SCOOTER, 95),
                        new AvailableVehicle("EB-002", VehicleType.E_BIKE, 60))),
                new HubAvailability("HUB-01", "Centro", 1200L, List.of(
                        new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80))));
    }

    @Test
    void noAvailableVehiclesMeansNoHubs() {
        var search= VehicleSearch.of("HUB-09", null, null, null);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of());

        assertThat(service.search(search)).isEmpty();
    }
}

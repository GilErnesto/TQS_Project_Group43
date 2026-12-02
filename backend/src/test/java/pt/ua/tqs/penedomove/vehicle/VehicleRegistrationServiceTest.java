package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry.HubSlot;

class VehicleRegistrationServiceTest {

    private static final NewVehicle SCOOTER= new NewVehicle("es-051", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-01");
    private static final RegisteredVehicle REGISTERED= new RegisteredVehicle(
            "ES-051", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-01", VehicleState.UNAVAILABLE, 0, null);

    private VehicleRegistry registry;
    private ClientRepository clients;
    private VehicleRegistrationService service;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        clients= mock(ClientRepository.class);
        service= new VehicleRegistrationService(registry, clients);
        given(clients.findById("c1")).willReturn(Optional.of(new Client("c1", "Penedo", ClientType.MUNICIPALITY)));
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c1", 3, 2)));
    }

    @Test
    void newVehicleWaitsForItsFirstTelemetryAsUnavailableWithAnUppercaseCode() {
        assertThat(service.register(SCOOTER)).isEqualTo(REGISTERED);

        verify(registry).register(REGISTERED);
    }

    @Test
    void duplicateIdentifierIsRefusedWhateverItsCase() {
        given(registry.codeTaken("ES-051")).willReturn(true);

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(VehicleCodeTakenException.class);
        verify(registry, never()).register(any());
    }

    @Test
    void concurrentDuplicateIsAlsoRefused() {
        willThrow(new DuplicateKeyException("vehicle_code_key")).given(registry).register(any());

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(VehicleCodeTakenException.class);
    }

    @Test
    void unknownOrRemovedClientIsRefused() {
        var vehicle= new NewVehicle("ES-052", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "gone", "HUB-01");

        assertThatThrownBy(() -> service.register(vehicle))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown client");
    }

    @Test
    void unknownHubIsRefused() {
        var vehicle= new NewVehicle("ES-053", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-99");

        assertThatThrownBy(() -> service.register(vehicle))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown hub");
    }

    @Test
    void hubOfAnotherClientIsRefused() {
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c2", 3, 0)));

        assertThatThrownBy(() -> service.register(SCOOTER))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("The hub belongs to another client");
    }

    @Test
    void fullHubIsRefused() {
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c1", 3, 3)));

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(HubFullException.class);
        verify(registry, never()).register(any());
    }

    @Test
    void registeredVehicleIsFoundWhateverTheCaseOfItsCode() {
        given(registry.find("ES-051")).willReturn(Optional.of(REGISTERED));

        assertThat(service.vehicle("es-051")).isEqualTo(REGISTERED);
        assertThatThrownBy(() -> service.vehicle("ES-404")).isInstanceOf(VehicleNotFoundException.class);
    }
}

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
        // Testa: um veículo novo entra como UNAVAILABLE, sem bateria nem leitura, com o código em maiúsculas.
        // Como: regista o SCOOTER com código "es-051" usando mocks de cliente c1 e hub HUB-01 com lugar livre.
        // Espera: devolve o REGISTERED (ES-051, UNAVAILABLE, bateria 0, sem leitura) e register chamado com ele.
        assertThat(service.register(SCOOTER)).isEqualTo(REGISTERED);

        verify(registry).register(REGISTERED);
    }

    @Test
    void duplicateIdentifierIsRefusedWhateverItsCase() {
        // Testa: um código já existente é recusado antes de gravar, qualquer que seja a capitalização.
        // Como: mocka codeTaken("ES-051") a true e tenta registar o SCOOTER com código "es-051".
        // Espera: VehicleCodeTakenException e register nunca chamado.
        given(registry.codeTaken("ES-051")).willReturn(true);

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(VehicleCodeTakenException.class);
        verify(registry, never()).register(any());
    }

    @Test
    void concurrentDuplicateIsAlsoRefused() {
        // Testa: uma violação de chave única na gravação (corrida entre pedidos) vira VehicleCodeTakenException.
        // Como: mocka register para lançar DuplicateKeyException "vehicle_code_key" e regista o SCOOTER.
        // Espera: VehicleCodeTakenException.
        willThrow(new DuplicateKeyException("vehicle_code_key")).given(registry).register(any());

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(VehicleCodeTakenException.class);
    }

    @Test
    void unknownOrRemovedClientIsRefused() {
        // Testa: um cliente inexistente ou removido é recusado com a mensagem "Unknown client".
        // Como: regista um veículo ES-052 com o cliente "gone", que o mock de clientes não encontra.
        // Espera: InvalidVehicleException com a mensagem "Unknown client".
        var vehicle= new NewVehicle("ES-052", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "gone", "HUB-01");

        assertThatThrownBy(() -> service.register(vehicle))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown client");
    }

    @Test
    void unknownHubIsRefused() {
        // Testa: um hub inexistente é recusado com a mensagem "Unknown hub".
        // Como: regista um veículo ES-053 no hub HUB-99, que o mock do registo não encontra.
        // Espera: InvalidVehicleException com a mensagem "Unknown hub".
        var vehicle= new NewVehicle("ES-053", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-99");

        assertThatThrownBy(() -> service.register(vehicle))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown hub");
    }

    @Test
    void hubOfAnotherClientIsRefused() {
        // Testa: um hub de outro cliente não aceita o veículo.
        // Como: mocka lockHub("HUB-01") com um hub do cliente c2 e regista o SCOOTER do cliente c1.
        // Espera: InvalidVehicleException com a mensagem "The hub belongs to another client".
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c2", 3, 0)));

        assertThatThrownBy(() -> service.register(SCOOTER))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("The hub belongs to another client");
    }

    @Test
    void fullHubIsRefused() {
        // Testa: um hub sem lugares livres recusa o novo veículo sem o gravar.
        // Como: mocka lockHub("HUB-01") com um hub do cliente c1 cheio e regista o SCOOTER.
        // Espera: HubFullException e register nunca chamado.
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c1", 3, 3)));

        assertThatThrownBy(() -> service.register(SCOOTER)).isInstanceOf(HubFullException.class);
        verify(registry, never()).register(any());
    }

    @Test
    void registeredVehicleIsFoundWhateverTheCaseOfItsCode() {
        // Testa: a consulta de um veículo ignora a capitalização do código e falha para códigos inexistentes.
        // Como: mocka find("ES-051") e consulta "es-051" e depois "ES-404", que não tem resultado.
        // Espera: devolve o REGISTERED para "es-051" e VehicleNotFoundException para "ES-404".
        given(registry.find("ES-051")).willReturn(Optional.of(REGISTERED));

        assertThat(service.vehicle("es-051")).isEqualTo(REGISTERED);
        assertThatThrownBy(() -> service.vehicle("ES-404")).isInstanceOf(VehicleNotFoundException.class);
    }
}

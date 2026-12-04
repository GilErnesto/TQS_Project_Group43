package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry.HubSlot;

@SpringBootTest
@Transactional
class JdbcVehicleRegistryIT {

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Registry Org");
        hub= fixtures.hub(client, 3);
    }

    private RegisteredVehicle newVehicle(String code) {
        return new RegisteredVehicle(code, VehicleType.E_SCOOTER, "Xiaomi 4 Pro", client, hub, VehicleState.UNAVAILABLE, 0, null);
    }

    @Test
    void registeredVehicleKeepsItsModelClientAndHub() {
        // Testa: que um veículo registado por JDBC mantém modelo, cliente e hub, e fica visível pelo JPA.
        // Como: regista RG-001 (E_SCOOTER, Xiaomi 4 Pro) pelo VehicleRegistry e lê-o pelo registry e pelo repositório.
        // Espera: find devolve o mesmo veículo e findById devolve UNAVAILABLE, bateria 0 e sem leitura.
        var vehicle= newVehicle("RG-001");

        registry.register(vehicle);

        assertThat(registry.find("RG-001")).contains(vehicle);
        assertThat(vehicles.findById("RG-001")).contains(
                new Vehicle("RG-001", VehicleState.UNAVAILABLE, 0, null, client, VehicleType.E_SCOOTER));
    }

    @Test
    void unknownVehicleIsNotFound() {
        // Testa: que procurar um código de veículo inexistente não devolve nada.
        // Como: find com o código NOPE-1 numa base sem esse veículo.
        // Espera: Optional vazio.
        assertThat(registry.find("NOPE-1")).isEmpty();
    }

    @Test
    void codeIsTakenOnceRegistered() {
        // Testa: que um código fica ocupado depois de registado e que um segundo registo com o mesmo código falha.
        // Como: codeTaken antes e depois de registar RG-002, seguido de novo register com o mesmo código.
        // Espera: false antes, true depois, e DuplicateKeyException no segundo registo.
        assertThat(registry.codeTaken("RG-002")).isFalse();

        registry.register(newVehicle("RG-002"));

        assertThat(registry.codeTaken("RG-002")).isTrue();
        assertThatThrownBy(() -> registry.register(newVehicle("RG-002"))).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void hubSlotCountsTheVehiclesThatAreNotRetired() {
        // Testa: que a vaga do hub conta só os veículos que não estão RETIRED.
        // Como: três veículos no hub (AVAILABLE, MAINTENANCE e RETIRED) e lockHub do hub de capacidade 3.
        // Espera: HubSlot com capacidade 3 e 2 veículos ocupados.
        fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        fixtures.vehicle(client, hub, "E_BIKE", "MAINTENANCE");
        fixtures.vehicle(client, hub, "E_BIKE", "RETIRED");

        assertThat(registry.lockHub(hub)).contains(new HubSlot(hub, client, 3, 2));
    }

    @Test
    void unknownHubHasNoSlot() {
        // Testa: que bloquear a vaga de um hub inexistente não devolve nada.
        // Como: lockHub com o código NO-HUB.
        // Espera: Optional vazio.
        assertThat(registry.lockHub("NO-HUB")).isEmpty();
    }

    @Test
    void removedHubHasNoSlot() {
        // Testa: que um hub removido (soft delete) deixa de ter vaga disponível.
        // Como: marca o hub como removido a 1 de dezembro de 2026 e chama lockHub.
        // Espera: Optional vazio.
        fixtures.removeHub(hub, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(registry.lockHub(hub)).isEmpty();
    }
}

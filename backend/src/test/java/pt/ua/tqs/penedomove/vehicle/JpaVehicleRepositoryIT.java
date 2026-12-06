package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.OTHER_DEMO_CLIENT;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JpaVehicleRepositoryIT {

    @Autowired
    private VehicleRepository repository;

    @Autowired
    private VehiclePermissionRepository permissions;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void seededSimulatorVehiclesBelongToTheDemoClient() {
        // Testa: que os veículos semeados EB-001 a EB-050 pertencem ao cliente demo como e-bikes.
        // Como: findById de EB-001 com verificação de cliente e tipo, e de EB-050 e EB-051 na base com dados demo.
        // Espera: EB-001 com DEMO_CLIENT e E_BIKE, EB-050 presente e EB-051 ausente.
        assertThat(repository.findById("EB-001")).hasValueSatisfying(vehicle -> {
            assertThat(vehicle.clientId()).isEqualTo(DEMO_CLIENT);
            assertThat(vehicle.type()).isEqualTo(VehicleType.E_BIKE);
        });
        assertThat(repository.findById("EB-050")).isPresent();
        assertThat(repository.findById("EB-051")).isEmpty();
    }

    @Test
    void newVehicleIsCreatedAndSavingAgainUpdatesIt() {
        // Testa: que guardar um veículo novo o cria e que guardar de novo com o mesmo código o atualiza.
        // Como: save de REPO-1 disponível e depois save de REPO-1 em manutenção, com bateria 40 e leitura.
        // Espera: findById devolve a versão atualizada.
        var created= new Vehicle("REPO-1", VehicleState.AVAILABLE, 90, null, OTHER_DEMO_CLIENT, VehicleType.E_SCOOTER);
        repository.save(created);
        var updated= new Vehicle("REPO-1", VehicleState.MAINTENANCE, 40, Instant.parse("2026-11-29T10:00:00Z"),
                OTHER_DEMO_CLIENT, VehicleType.E_SCOOTER);

        repository.save(updated);

        assertThat(repository.findById("REPO-1")).contains(updated);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsVehicles() {
        // Testa: que findByClientId devolve só os veículos do cliente pedido.
        // Como: guarda REPO-2 de um cliente de outra organização e consulta esse cliente e um identificador inválido.
        // Espera: lista com REPO-2 e só veículos desse clientId, e lista vazia para not-a-uuid.
        var other= new Vehicle("REPO-2", VehicleState.AVAILABLE, 90, null, OTHER_DEMO_CLIENT, VehicleType.E_BIKE);
        repository.save(other);

        assertThat(repository.findByClientId(OTHER_DEMO_CLIENT)).contains(other)
                .allSatisfy(vehicle -> assertThat(vehicle.clientId()).isEqualTo(OTHER_DEMO_CLIENT));
        assertThat(repository.findByClientId("not-a-uuid")).isEmpty();
    }

    @Test
    void permittedTypesComeFromTheClientsCurrentRules() {
        // Testa: que os tipos permitidos vêm das regras atuais do cliente, por perfil TOURIST ou RESIDENT.
        // Como: cliente novo com permissões E_BIKE para turista e E_BIKE e E_SCOOTER para residente, mais consultas ao demo.
        // Espera: turista vê só E_BIKE, residente vê os dois tipos, o demo vê ambos e o cliente sem regras nenhum.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Rules Client");
        fixtures.permissions(client, "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:RESIDENT");

        assertThat(permissions.permittedTypes(client, UserProfile.TOURIST)).containsExactly(VehicleType.E_BIKE);
        assertThat(permissions.permittedTypes(client, UserProfile.RESIDENT))
                .containsExactlyInAnyOrder(VehicleType.E_BIKE, VehicleType.E_SCOOTER);
        assertThat(permissions.permittedTypes(DEMO_CLIENT, UserProfile.TOURIST))
                .containsExactlyInAnyOrder(VehicleType.E_BIKE, VehicleType.E_SCOOTER);
        assertThat(permissions.permittedTypes(fixtures.client("No Rules"), UserProfile.RESIDENT)).isEmpty();
    }
}

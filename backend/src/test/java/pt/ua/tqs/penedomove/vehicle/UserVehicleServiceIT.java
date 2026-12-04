package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class UserVehicleServiceIT {

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private VehiclePermissionRepository permissions;

    @Autowired
    private JdbcClient jdbc;

    private ResidentService residents;
    private UserVehicleService service;
    private String clientA;
    private String clientB;
    private Vehicle bikeA;
    private Vehicle scooterA;
    private Vehicle bikeB;
    private Vehicle scooterB;

    @BeforeEach
    void setUp() {
        var fixtures= new Fixtures(jdbc);
        clientA= fixtures.client("Client A");
        clientB= fixtures.client("Client B");
        fixtures.permissions(clientA, "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:RESIDENT");
        fixtures.permissions(clientB, "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:RESIDENT");
        bikeA= new Vehicle("UV-A1", VehicleState.AVAILABLE, 90, null, clientA, VehicleType.E_BIKE);
        scooterA= new Vehicle("UV-A2", VehicleState.AVAILABLE, 90, null, clientA, VehicleType.E_SCOOTER);
        bikeB= new Vehicle("UV-B1", VehicleState.AVAILABLE, 90, null, clientB, VehicleType.E_BIKE);
        scooterB= new Vehicle("UV-B2", VehicleState.AVAILABLE, 90, null, clientB, VehicleType.E_SCOOTER);
        for (var vehicle : new Vehicle[] {bikeA, scooterA, bikeB, scooterB}) {
            vehicles.save(vehicle);
        }
        var accounts= Mockito.mock(AccountRepository.class);
        given(accounts.findByEmail("emma@example.com"))
                .willReturn(Optional.of(new Account("u1", "Emma", "emma@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(accounts.findByEmail("ghost@example.com")).willReturn(Optional.empty());
        residents= Mockito.mock(ResidentService.class);
        service= new UserVehicleService(vehicles, permissions, accounts, residents);
    }

    @Test
    void touristSeesOnlyTheTypesTheClientAllowsTourists() {
        // Testa: que um turista só vê os tipos de veículo que o cliente permite a turistas.
        // Como: o utilizador de teste não é residente aprovado do cliente A; consulta os veículos desse cliente na base real.
        // Espera: só a bicicleta UV-A1 do cliente A.
        given(residents.isApprovedResident("u1", clientA)).willReturn(false);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactly(bikeA);
    }

    @Test
    void approvedResidentOfThatClientAlsoSeesTheResidentOnlyTypes() {
        // Testa: que um residente aprovado do cliente também vê os tipos reservados a residentes.
        // Como: ResidentService mock devolve aprovado para o cliente A; consulta os veículos desse cliente.
        // Espera: bicicleta e trotinete do cliente A, UV-A1 e UV-A2.
        given(residents.isApprovedResident("u1", clientA)).willReturn(true);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactlyInAnyOrder(bikeA, scooterA);
    }

    @Test
    void beingResidentOfAnotherClientDoesNotUnlockThisOne() {
        // Testa: que ser residente de outro cliente não dá acesso aos veículos deste cliente.
        // Como: ResidentService aprovado só para o cliente B; consulta os veículos do cliente A e depois do cliente B.
        // Espera: o cliente A devolve só UV-A1 e o cliente B devolve UV-B1 e UV-B2.
        given(residents.isApprovedResident("u1", clientA)).willReturn(false);
        given(residents.isApprovedResident("u1", clientB)).willReturn(true);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactly(bikeA);
        assertThat(service.vehicles("emma@example.com", clientB)).containsExactlyInAnyOrder(bikeB, scooterB);
    }

    @Test
    void unknownClientHasNoVehicles() {
        // Testa: que um cliente inexistente não tem veículos disponíveis para o utilizador.
        // Como: consulta com o identificador zzz para uma conta válida.
        // Espera: lista vazia.
        assertThat(service.vehicles("emma@example.com", "zzz")).isEmpty();
    }

    @Test
    void unknownAccountIsDenied() {
        // Testa: que uma conta sem registo na base é recusada com acesso negado.
        // Como: consulta com ghost@example.com, que o repositório de contas mock não encontra.
        // Espera: AccessDeniedException.
        assertThatThrownBy(() -> service.vehicles("ghost@example.com", clientA)).isInstanceOf(AccessDeniedException.class);
    }
}

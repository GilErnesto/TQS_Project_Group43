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
        given(residents.isApprovedResident("u1", clientA)).willReturn(false);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactly(bikeA);
    }

    @Test
    void approvedResidentOfThatClientAlsoSeesTheResidentOnlyTypes() {
        given(residents.isApprovedResident("u1", clientA)).willReturn(true);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactlyInAnyOrder(bikeA, scooterA);
    }

    @Test
    void beingResidentOfAnotherClientDoesNotUnlockThisOne() {
        given(residents.isApprovedResident("u1", clientA)).willReturn(false);
        given(residents.isApprovedResident("u1", clientB)).willReturn(true);

        assertThat(service.vehicles("emma@example.com", clientA)).containsExactly(bikeA);
        assertThat(service.vehicles("emma@example.com", clientB)).containsExactlyInAnyOrder(bikeB, scooterB);
    }

    @Test
    void unknownClientHasNoVehicles() {
        assertThat(service.vehicles("emma@example.com", "zzz")).isEmpty();
    }

    @Test
    void unknownAccountIsDenied() {
        assertThatThrownBy(() -> service.vehicles("ghost@example.com", clientA)).isInstanceOf(AccessDeniedException.class);
    }
}

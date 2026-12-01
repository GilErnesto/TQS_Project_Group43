package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;
import pt.ua.tqs.penedomove.vehicle.VehicleState;

class ClientBackofficeServiceTest {

    private static final Account MANAGER_A= new Account("m1", "Carlos", "carlos@a.com", "hash", Role.CLIENT_MANAGER, "A");
    private static final Account MANAGER_NONE= new Account("m2", "Nobody", "nobody@x.com", "hash", Role.CLIENT_MANAGER, null);
    private static final Vehicle VEHICLE_A= new Vehicle("A-1", VehicleState.AVAILABLE, 80, null, "A");
    private static final Vehicle VEHICLE_B= new Vehicle("B-1", VehicleState.AVAILABLE, 80, null, "B");
    private static final Vehicle VEHICLE_FREE= new Vehicle("N-1", VehicleState.AVAILABLE, 80, null, null);
    private static final Account USER_A= new Account("u1", "Emma", "emma@a.com", "hash", Role.USER, "A");
    private static final Account USER_B= new Account("u2", "Rui", "rui@b.com", "hash", Role.USER, "B");

    private AccountRepository accounts;
    private VehicleRepository vehicles;
    private ClientBackofficeService service;

    @BeforeEach
    void setUp() {
        accounts= Mockito.mock(AccountRepository.class);
        vehicles= Mockito.mock(VehicleRepository.class);
        service= new ClientBackofficeService(accounts, vehicles);
        given(accounts.findByEmail("carlos@a.com")).willReturn(Optional.of(MANAGER_A));
        given(accounts.findByEmail("nobody@x.com")).willReturn(Optional.of(MANAGER_NONE));
        given(accounts.findByEmail("ghost@x.com")).willReturn(Optional.empty());
        given(vehicles.findByClientId("A")).willReturn(List.of(VEHICLE_A));
        given(vehicles.findById("A-1")).willReturn(Optional.of(VEHICLE_A));
        given(vehicles.findById("B-1")).willReturn(Optional.of(VEHICLE_B));
        given(vehicles.findById("N-1")).willReturn(Optional.of(VEHICLE_FREE));
        given(accounts.findByClientId("A")).willReturn(List.of(MANAGER_A, USER_A));
        given(accounts.findById("u1")).willReturn(Optional.of(USER_A));
        given(accounts.findById("u2")).willReturn(Optional.of(USER_B));
    }

    @Test
    void managerSeesOnlyTheVehiclesOfTheirOrganisation() {
        assertThat(service.vehicles("carlos@a.com")).containsExactly(VEHICLE_A);
    }

    @Test
    void managerSeesTheirOrganisationsVehicleById() {
        assertThat(service.vehicle("carlos@a.com", "A-1")).isEqualTo(VEHICLE_A);
    }

    @Test
    void anotherOrganisationsUnownedOrUnknownVehicleIsNotFound() {
        for (var id : new String[] {"B-1", "N-1", "zzz"}) {
            assertThatThrownBy(() -> service.vehicle("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerSeesOnlyTheUsersOfTheirOrganisation() {
        assertThat(service.users("carlos@a.com")).containsExactly(MANAGER_A, USER_A);
    }

    @Test
    void managerSeesTheirOrganisationsUserById() {
        assertThat(service.user("carlos@a.com", "u1")).isEqualTo(USER_A);
    }

    @Test
    void anotherOrganisationsOrUnknownUserIsNotFound() {
        for (var id : new String[] {"u2", "zzz"}) {
            assertThatThrownBy(() -> service.user("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerWithoutOrganisationIsDeniedEverything() {
        assertThatThrownBy(() -> service.vehicles("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.vehicle("nobody@x.com", "N-1")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.users("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.user("nobody@x.com", "u1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unknownManagerAccountIsDenied() {
        assertThatThrownBy(() -> service.vehicles("ghost@x.com")).isInstanceOf(AccessDeniedException.class);
    }
}
